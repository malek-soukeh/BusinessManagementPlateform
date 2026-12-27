package com.businessmanagementplateform.backend;

import com.businessmanagementplateform.backend.dto.RefuseDeliveryRequest;
import com.businessmanagementplateform.backend.dto.CourierCashResponse;
import com.businessmanagementplateform.backend.dto.HandOverRequest;
import com.businessmanagementplateform.backend.dto.CashHandoverResponse;
import com.businessmanagementplateform.backend.enums.PaymentStatus;
import com.businessmanagementplateform.backend.service.CourierCashService;
import com.businessmanagementplateform.backend.enums.PaymentMethod;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.dto.CreditNoteResponse;
import com.businessmanagementplateform.backend.dto.CreateCreditNoteRequest;
import com.businessmanagementplateform.backend.dto.InvoiceResponse;
import com.businessmanagementplateform.backend.dto.CreateInvoiceRequest;
import com.businessmanagementplateform.backend.dto.CreatePaymentRequest;
import com.businessmanagementplateform.backend.service.InvoiceService;
import com.businessmanagementplateform.backend.service.PaymentService;
import java.time.Duration;
import java.time.Instant;
import com.businessmanagementplateform.backend.dto.AssignDeliveryRequest;
import com.businessmanagementplateform.backend.dto.CourierResponse;
import com.businessmanagementplateform.backend.dto.CreateOrderRequest;
import com.businessmanagementplateform.backend.dto.DeliveryResponse;
import com.businessmanagementplateform.backend.dto.FailDeliveryRequest;
import com.businessmanagementplateform.backend.dto.OrderItemRequest;
import com.businessmanagementplateform.backend.entity.Category;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.DeliveryFailureReason;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.enums.RoleType;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.repository.RoleRepository;
import com.businessmanagementplateform.backend.service.DeliveryService;
import com.businessmanagementplateform.backend.service.OrderService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The life of a delivery against the real database (V17, queries, locks). Everything is rolled back. */
@SpringBootTest
@Transactional
class DeliveryFlowTest {

    @Autowired
    private DeliveryService deliveries;
    @Autowired
    private OrderService orders;
    @Autowired
    private RoleRepository roles;
    @Autowired
    private EntityManager em;
    @Autowired
    private InvoiceService invoiceService;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    private CourierCashService courierCash;

    private final String run = UUID.randomUUID().toString().substring(0, 8);

    private User user(String name, RoleType role) {
        User user = User.builder().firstName(name).lastName(run).email(name + "-" + run + "@test.tn").password("x")
                .role(roles.findByName(role).orElseThrow()).build();
        em.persist(user);
        return user;
    }

    private Long confirmedOrder(User manager, Customer customer, Product product) {
        Long id = orders.create(new CreateOrderRequest(customer.getId(),
                List.of(new OrderItemRequest(product.getId(), 2))), manager.getEmail()).id();
        orders.changeStatus(id, OrderStatus.CONFIRMED, manager.getEmail());
        return id;
    }

    @Test
    void aCourierSeesAndDeliversOnlyHisOrders() {
        User manager = user("manager", RoleType.MANAGER);
        User courier = user("livreur", RoleType.COURIER);
        User other = user("autre", RoleType.COURIER);
        Customer customer = Customer.builder().firstName("Sami").lastName("Test").email("sami-" + run + "@test.tn")
                .address("Tunis").build();
        em.persist(customer);
        Category category = Category.builder().name("Test " + run).build();
        em.persist(category);
        Product product = Product.builder().taxRate(new BigDecimal("19.00")).reference("T-" + run).name("Produit").category(category)
                .purchasePrice(new BigDecimal("5.000")).sellingPrice(new BigDecimal("10.000"))
                .quantity(10).minimumStock(0).build();
        em.persist(product);
        em.flush();

        Long undated = confirmedOrder(manager, customer, product);
        Long dated = confirmedOrder(manager, customer, product);
        Long foreign = confirmedOrder(manager, customer, product);
        deliveries.assign(undated, new AssignDeliveryRequest(courier.getId(), null, null, null, null));
        deliveries.assign(dated, new AssignDeliveryRequest(courier.getId(), null, null, LocalDate.of(2030, 1, 2), null));
        Long foreignDelivery = deliveries.assign(foreign,
                new AssignDeliveryRequest(other.getId(), null, null, null, null)).id();
        em.flush();
        em.clear();

        List<DeliveryResponse> open = deliveries.findAll(false, courier.getEmail(), PageRequest.of(0, 20)).content();
        // The one with a planned date comes first.
        assertThat(open).extracting(DeliveryResponse::orderId).containsExactly(dated, undated);
        assertThat(open.get(0).items()).hasSize(1);
        assertThatThrownBy(() -> deliveries.start(foreignDelivery, courier.getEmail()))
                .hasMessageContaining("not found");

        Long id = open.get(0).id();
        assertThatThrownBy(() -> deliveries.complete(id, "Sami", null, courier.getEmail()))
                .isInstanceOf(ConflictException.class);
        deliveries.start(id, courier.getEmail());
        DeliveryResponse failed = deliveries.fail(id,
                new FailDeliveryRequest(DeliveryFailureReason.REFUSED, null), courier.getEmail());
        assertThat(failed.status()).isEqualTo("CONFIRMED");
        assertThat(failed.failureReason()).isEqualTo("REFUSED");

        // A manager can do it for him, and for an order shipped without any courier.
        deliveries.start(id, courier.getEmail());
        deliveries.failByManager(dated, new FailDeliveryRequest(DeliveryFailureReason.OTHER, "Panne"));
        assertThat(deliveries.findByOrder(dated, null).orElseThrow().failureNote()).isEqualTo("Panne");
        Long alone = confirmedOrder(manager, customer, product);
        orders.changeStatus(alone, OrderStatus.SHIPPED, manager.getEmail());
        deliveries.failByManager(alone, new FailDeliveryRequest(DeliveryFailureReason.REFUSED, null));
        assertThat(orders.findById(alone, null).status()).isEqualTo("CONFIRMED");

        DeliveryResponse again = deliveries.start(id, courier.getEmail());
        assertThat(again.startedAt()).isNotNull();
        assertThat(again.failedAt()).isNull();
        assertThat(again.failedAttempts()).isEqualTo(2);
        DeliveryResponse done = deliveries.complete(id, "Sami", null, courier.getEmail());
        assertThat(done.status()).isEqualTo("DELIVERED");
        assertThat(done.deliveredAt()).isNotNull();
        // Invoiced by itself at the delivery, with the default setting.
        assertThat(em.createQuery("select count(i) from Invoice i where i.order.id = :id", Long.class)
                .setParameter("id", dated).getSingleResult()).isEqualTo(1);
        em.clear();

        assertThat(deliveries.findAll(true, courier.getEmail(), PageRequest.of(0, 20)).content())
                .extracting(DeliveryResponse::recipientName).containsExactly("Sami");
        assertThat(deliveries.findAll(false, courier.getEmail(), PageRequest.of(0, 20)).content()).hasSize(1);
        assertThat(deliveries.couriers()).extracting(CourierResponse::id).contains(courier.getId(), other.getId());
    }

    @Test
    void theCustomerPaysTheCourier_andAnOrderNotDeliveredIsCancelledByItself() {
        User manager = user("manager", RoleType.MANAGER);
        User courier = user("livreur", RoleType.COURIER);
        Customer customer = Customer.builder().firstName("Sami").lastName("Test").address("Tunis").build();
        em.persist(customer);
        Category category = Category.builder().name("Test " + run).build();
        em.persist(category);
        Product product = Product.builder().taxRate(new BigDecimal("19.00")).reference("T-" + run).name("Produit").category(category)
                .purchasePrice(new BigDecimal("5.000")).sellingPrice(new BigDecimal("10.000"))
                .quantity(10).minimumStock(0).build();
        em.persist(product);
        em.flush();

        // Paid by card at the delivery: the invoice made at the delivery is settled at once.
        Long paid = confirmedOrder(manager, customer, product);
        Long paidDelivery = deliveries.assign(paid, new AssignDeliveryRequest(courier.getId(), null, null, null, null)).id();
        assertThat(deliveries.start(paidDelivery, courier.getEmail()).amountDue()).isEqualByComparingTo("24.800");
        deliveries.complete(paidDelivery, "Sami", PaymentMethod.CARD, courier.getEmail());
        Invoice invoice = em.createQuery("select i from Invoice i where i.order.id = :id", Invoice.class)
                .setParameter("id", paid).getSingleResult();
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PAID);
        assertThat(invoiceService.paidAmount(invoice.getId())).isEqualByComparingTo(invoice.getTotalAmount());

        // The customer gives one unit back to the courier, who refunds him.
        assertThat(deliveries.invoice(paidDelivery, courier.getEmail()).id()).isEqualTo(invoice.getId());
        Long line = invoice.getOrder().getItems().get(0).getId();
        CreditNoteResponse note = deliveries.recordReturn(paidDelivery, new CreateCreditNoteRequest("Abîmé", true,
                PaymentMethod.CASH, List.of(new CreateCreditNoteRequest.Item(line, 1))), courier.getEmail());
        assertThat(note.refundAmount()).isEqualByComparingTo(note.totalAmount());

        // Not delivered, with an advance payment: cancelled once the delay is over, money and stock given back.
        Long failed = confirmedOrder(manager, customer, product);
        Long failedDelivery = deliveries.assign(failed, new AssignDeliveryRequest(courier.getId(), null, null, null, null)).id();
        deliveries.start(failedDelivery, courier.getEmail());
        InvoiceResponse advance = invoiceService.generate(new CreateInvoiceRequest(failed, null, null));
        paymentService.record(advance.id(), new CreatePaymentRequest(advance.totalAmount(), PaymentMethod.CASH, null),
                manager.getEmail());
        DeliveryResponse failure = deliveries.fail(failedDelivery,
                new FailDeliveryRequest(DeliveryFailureReason.CUSTOMER_ABSENT, null), courier.getEmail());
        assertThat(failure.autoCancelAt()).isEqualTo(failure.failedAt().plus(Duration.ofHours(24)));
        assertThat(orders.cancelAfterFailedDelivery(failed, Instant.now().minus(Duration.ofHours(24)))).isFalse();
        em.flush();
        em.clear();
        int stock = em.find(Product.class, product.getId()).getQuantity();

        assertThat(orders.cancelAfterFailedDelivery(failed, Instant.now().plusSeconds(60))).isTrue();
        em.flush();
        em.clear();

        assertThat(orders.findById(failed, null).status()).isEqualTo("CANCELLED");
        assertThat(em.find(Invoice.class, advance.id()).getStatus()).isEqualTo(InvoiceStatus.CANCELLED);
        assertThat(invoiceService.paidAmount(advance.id())).isEqualByComparingTo("0");
        assertThat(em.find(Product.class, product.getId()).getQuantity()).isEqualTo(stock + 2);
    }
    @Test
    void theCourierHandsOverWhatHeCollected_afterAPartialRefusal() {
        User manager = user("manager", RoleType.MANAGER);
        User courier = user("livreur", RoleType.COURIER);
        Customer customer = Customer.builder().firstName("Sami").lastName("Test").address("Tunis").build();
        em.persist(customer);
        Category category = Category.builder().name("Test " + run).build();
        em.persist(category);
        Product product = Product.builder().taxRate(new BigDecimal("19.00")).reference("T-" + run).name("Produit").category(category)
                .purchasePrice(new BigDecimal("5.000")).sellingPrice(new BigDecimal("10.000"))
                .quantity(10).minimumStock(0).build();
        em.persist(product);
        em.flush();

        // The customer takes 1 of the 2 units: the order, its amount and the stock follow.
        Long refusedOrder = confirmedOrder(manager, customer, product);
        Long refusedDelivery = deliveries.assign(refusedOrder,
                new AssignDeliveryRequest(courier.getId(), null, null, null, null)).id();
        Long line = deliveries.start(refusedDelivery, courier.getEmail()).items().get(0).orderItemId();
        DeliveryResponse refused = deliveries.refuse(refusedDelivery, new RefuseDeliveryRequest("Carton abîmé",
                List.of(new RefuseDeliveryRequest.Item(line, 1))), courier.getEmail());
        assertThat(refused.items().get(0).quantity()).isEqualTo(1);
        assertThat(refused.amountDue()).isEqualByComparingTo("12.900");
        em.flush();
        em.clear();
        assertThat(em.find(Product.class, product.getId()).getQuantity()).isEqualTo(9);

        // He pays the 12.900 in cash, at once.
        deliveries.complete(refusedDelivery, "Sami", PaymentMethod.CASH, courier.getEmail());
        Invoice invoice = em.createQuery("select i from Invoice i where i.order.id = :id", Invoice.class)
                .setParameter("id", refusedOrder).getSingleResult();
        assertThat(invoice.getTotalAmount()).isEqualByComparingTo("12.900");
        assertThat(invoice.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);

        // Another one pays by cheque.
        Long checkOrder = confirmedOrder(manager, customer, product);
        Long checkDelivery = deliveries.assign(checkOrder,
                new AssignDeliveryRequest(courier.getId(), null, null, null, null)).id();
        deliveries.start(checkDelivery, courier.getEmail());
        deliveries.complete(checkDelivery, "Sami", PaymentMethod.CHECK, courier.getEmail());

        CourierCashResponse held = courierCash.mine(courier.getEmail());
        assertThat(held.cashAmount()).isEqualByComparingTo("12.900");
        assertThat(held.checkCount()).isEqualTo(1);
        assertThat(held.checkAmount()).isEqualByComparingTo("24.800");
        assertThatThrownBy(() -> courierCash.handOver(courier.getId(),
                new HandOverRequest(new BigDecimal("12.900"), new BigDecimal("11.900"), null), manager.getEmail()))
                .hasMessageContaining("needs a note");

        CashHandoverResponse handover = courierCash.handOver(courier.getId(),
                new HandOverRequest(new BigDecimal("12.900"), new BigDecimal("11.900"), "Manque 1 DT"), manager.getEmail());

        assertThat(handover.difference()).isEqualByComparingTo("-1.000");
        assertThat(handover.checkCount()).isEqualTo(1);
        assertThat(courierCash.mine(courier.getEmail()).items()).isEmpty();
        assertThat(courierCash.history(PageRequest.of(0, 5)).content()).extracting(CashHandoverResponse::id)
                .contains(handover.id());
    }
}
