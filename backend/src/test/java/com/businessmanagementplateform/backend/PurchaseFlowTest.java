package com.businessmanagementplateform.backend;

import com.businessmanagementplateform.backend.document.PurchaseOrderPdfService;
import com.businessmanagementplateform.backend.dto.CreatePurchaseOrderRequest;
import com.businessmanagementplateform.backend.dto.PurchaseOrderResponse;
import com.businessmanagementplateform.backend.dto.ReceivePurchaseRequest;
import com.businessmanagementplateform.backend.dto.SupplierRequest;
import com.businessmanagementplateform.backend.dto.SupplierResponse;
import com.businessmanagementplateform.backend.entity.Category;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.PurchaseOrderStatus;
import com.businessmanagementplateform.backend.enums.RoleType;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.repository.RoleRepository;
import com.businessmanagementplateform.backend.service.PurchaseOrderService;
import com.businessmanagementplateform.backend.service.StockService;
import com.businessmanagementplateform.backend.service.SupplierService;
import jakarta.persistence.EntityManager;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Suppliers, purchase orders and receptions against the real database (V28). Rolled back. */
@SpringBootTest
@Transactional
class PurchaseFlowTest {

    @Autowired
    private SupplierService suppliers;
    @Autowired
    private PurchaseOrderService purchases;
    @Autowired
    private PurchaseOrderPdfService pdfs;
    @Autowired
    private StockService stock;
    @Autowired
    private RoleRepository roles;
    @Autowired
    private EntityManager em;

    private final String run = UUID.randomUUID().toString().substring(0, 8);
    private User manager;
    private Product product;
    private SupplierResponse supplier;

    /** 10 units in stock at a cost of 5.000. */
    @BeforeEach
    void setUp() {
        manager = User.builder().firstName("Manager").lastName(run).email("m-" + run + "@test.tn").password("x")
                .role(roles.findByName(RoleType.MANAGER).orElseThrow()).build();
        em.persist(manager);
        Category category = Category.builder().name("Test " + run).build();
        em.persist(category);
        product = Product.builder().taxRate(new BigDecimal("19.00")).reference("A-" + run).name("Huile").category(category)
                .purchasePrice(new BigDecimal("5.000")).sellingPrice(new BigDecimal("9.000")).quantity(10).minimumStock(0).build();
        em.persist(product);
        em.flush();
        supplier = suppliers.create(new SupplierRequest("Huilerie " + run, "Mme Ben Ali", "Contact@Huilerie.tn", null,
                "Sfax", "mf-" + run, null));
    }

    @Autowired
    private com.businessmanagementplateform.backend.repository.PurchaseOrderRepository purchaseOrders;

    /** Units of the product still expected from the suppliers (D55). */
    private long incoming() {
        em.flush();
        return purchaseOrders.incomingQuantities(PurchaseOrderStatus.EXPECTED).stream()
                .filter(row -> row.getProductId().equals(product.getId()))
                .mapToLong(row -> row.getQuantity()).sum();
    }

    private void reload() {
        em.flush();
        em.clear();
    }

    private Product product() {
        return em.find(Product.class, product.getId());
    }

    private PurchaseOrderResponse order(int quantity, String cost) {
        return purchases.create(new CreatePurchaseOrderRequest(supplier.id(), null, "Livraison à Tunis",
                List.of(new CreatePurchaseOrderRequest.Item(product.getId(), quantity, new BigDecimal(cost)))), manager.getEmail());
    }

    private PurchaseOrderResponse receive(PurchaseOrderResponse order, int quantity) {
        PurchaseOrderResponse received = purchases.receive(order.id(), new ReceivePurchaseRequest(
                List.of(new ReceivePurchaseRequest.Item(order.items().get(0).id(), quantity)), "BL 42"), manager.getEmail());
        reload();
        return received;
    }

    private void assertRefused(ErrorCode code, ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConflictException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
    }

    @Test
    void aSupplierIsSavedCleanAndFoundBySearch() {
        assertThat(supplier.email()).isEqualTo("contact@huilerie.tn");
        assertThat(supplier.taxNumber()).isEqualTo(("mf-" + run).toUpperCase());
        assertThat(suppliers.findAll(run, true, PageRequest.of(0, 10)).content()).extracting(SupplierResponse::id)
                .containsExactly(supplier.id());
        assertRefused(ErrorCode.TAX_NUMBER_ALREADY_USED, () -> suppliers.create(
                new SupplierRequest("Autre", null, null, null, null, "MF-" + run, null)));
    }

    @Test
    void theReceptionsFillTheStockAtTheWeightedAverageCost() {
        PurchaseOrderResponse order = order(20, "8.000");
        assertThat(order.orderNumber()).matches("BC-\\d{4}-\\d{5}");
        assertThat(order.status()).isEqualTo("DRAFT");
        assertThat(order.totalAmount()).isEqualByComparingTo("160.000");
        assertRefused(ErrorCode.PURCHASE_ORDER_NOT_RECEIVABLE, () -> receive(order, 1));
        purchases.changeStatus(order.id(), PurchaseOrderStatus.SENT);
        assertRefused(ErrorCode.PURCHASE_ORDER_NOT_MODIFIABLE, () -> purchases.update(order.id(),
                new CreatePurchaseOrderRequest(supplier.id(), null, null,
                        List.of(new CreatePurchaseOrderRequest.Item(product.getId(), 1, BigDecimal.ONE)))));
        em.clear();

        assertThat(incoming()).isEqualTo(20);

        // 10 at 5.000 and 10 at 8.000: 6.500.
        PurchaseOrderResponse partly = receive(order, 10);
        assertThat(incoming()).isEqualTo(10);
        assertThat(partly.status()).isEqualTo("PARTIALLY_RECEIVED");
        assertThat(product().getQuantity()).isEqualTo(20);
        assertThat(product().getPurchasePrice()).isEqualByComparingTo("6.500");
        assertRefused(ErrorCode.RECEIVED_QUANTITY_TOO_HIGH, () -> receive(order, 11));
        em.clear();
        assertRefused(ErrorCode.INVALID_PURCHASE_TRANSITION,
                () -> purchases.changeStatus(order.id(), PurchaseOrderStatus.CANCELLED));
        em.clear();

        PurchaseOrderResponse done = receive(order, 10);
        assertThat(done.status()).isEqualTo("RECEIVED");
        assertThat(incoming()).isZero();
        assertThat(done.items().get(0).receivedQuantity()).isEqualTo(20);
        // 20 at 6.500 and 10 at 8.000: 7.000.
        assertThat(product().getPurchasePrice()).isEqualByComparingTo("7.000");
        assertThat(done.receptions()).hasSize(2).allSatisfy(reception -> {
            assertThat(reception.quantity()).isEqualTo(10);
            assertThat(reception.note()).contains(order.orderNumber(), "BL 42");
        });
        assertThat(stock.history(product.getId(), PageRequest.of(0, 5)).content().get(0).reason()).isEqualTo("PURCHASE_RECEIVED");
        assertThat(pdfs.render(order.id()).content()).isNotEmpty();
    }

    @Test
    void anOrderPartlyReceivedIsClosed_andAnInactiveSupplierGetsNoNewOrder() {
        PurchaseOrderResponse order = order(5, "6.000");
        purchases.changeStatus(order.id(), PurchaseOrderStatus.SENT);
        receive(order, 2);
        assertRefused(ErrorCode.NOTHING_RECEIVED, () -> purchases.receive(order.id(),
                new ReceivePurchaseRequest(List.of(new ReceivePurchaseRequest.Item(order.items().get(0).id(), 0)), null),
                manager.getEmail()));
        em.clear();

        assertThat(purchases.changeStatus(order.id(), PurchaseOrderStatus.CLOSED).status()).isEqualTo("CLOSED");
        reload();
        assertRefused(ErrorCode.PURCHASE_ORDER_NOT_RECEIVABLE, () -> receive(order, 1));
        em.clear();

        suppliers.setActive(supplier.id(), false);
        assertRefused(ErrorCode.SUPPLIER_INACTIVE, () -> order(1, "1.000"));

    }

    @Test
    void aDraftIsChangedOrCancelled_butAProductAppearsOnce() {
        PurchaseOrderResponse order = order(5, "6.000");
        PurchaseOrderResponse changed = purchases.update(order.id(), new CreatePurchaseOrderRequest(supplier.id(), null, null,
                List.of(new CreatePurchaseOrderRequest.Item(product.getId(), 3, new BigDecimal("7.25")))));
        assertThat(changed.totalAmount()).isEqualByComparingTo("21.750");
        assertRefused(ErrorCode.DUPLICATE_PURCHASE_PRODUCT, () -> purchases.create(new CreatePurchaseOrderRequest(supplier.id(),
                null, null, List.of(new CreatePurchaseOrderRequest.Item(product.getId(), 1, BigDecimal.ONE),
                new CreatePurchaseOrderRequest.Item(product.getId(), 2, BigDecimal.ONE))), manager.getEmail()));
        em.clear();
        assertThat(purchases.changeStatus(order.id(), PurchaseOrderStatus.CANCELLED).status()).isEqualTo("CANCELLED");
        assertThat(purchases.findAll(null, PurchaseOrderStatus.CANCELLED, supplier.id(), PageRequest.of(0, 5)).content())
                .hasSize(1);
    }
}
