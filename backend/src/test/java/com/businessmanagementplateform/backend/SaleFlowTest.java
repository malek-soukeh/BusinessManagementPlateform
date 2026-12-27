package com.businessmanagementplateform.backend;

import com.businessmanagementplateform.backend.dto.CreateSaleRequest;
import com.businessmanagementplateform.backend.dto.CancelSaleRequest;
import com.businessmanagementplateform.backend.dto.DaySalesResponse;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.InvalidRequestException;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.time.LocalDate;
import com.businessmanagementplateform.backend.dto.SaleItemRequest;
import com.businessmanagementplateform.backend.dto.SaleTenderRequest;
import com.businessmanagementplateform.backend.dto.SaleResponse;
import com.businessmanagementplateform.backend.entity.Category;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.PaymentMethod;
import com.businessmanagementplateform.backend.enums.RoleType;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.repository.CategoryRepository;
import com.businessmanagementplateform.backend.repository.ProductRepository;
import com.businessmanagementplateform.backend.repository.RoleRepository;
import com.businessmanagementplateform.backend.repository.UserRepository;
import com.businessmanagementplateform.backend.service.InvoiceService;
import com.businessmanagementplateform.backend.service.PaymentService;
import com.businessmanagementplateform.backend.service.SaleService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

/**
 * A counter sale against the real database. The complete sale is rolled back; the failed one is not inside a
 * transaction of the test, to prove that the sale cancels itself: its three fixtures are deleted afterwards.
 */
@SpringBootTest
class SaleFlowTest {

    @Autowired
    private SaleService sales;
    @Autowired
    private InvoiceService invoices;
    @MockitoSpyBean
    private PaymentService payments;
    @Autowired
    private RoleRepository roles;
    @Autowired
    private UserRepository users;
    @Autowired
    private CategoryRepository categories;
    @Autowired
    private ProductRepository products;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User cashier;
    private Category category;
    private Product product;

    @BeforeEach
    void createFixtures() {
        String run = UUID.randomUUID().toString().substring(0, 8);
        cashier = users.saveAndFlush(User.builder().firstName("Rim").lastName(run).email("rim-" + run + "@test.tn")
                .password("x").role(roles.findByName(RoleType.CASHIER).orElseThrow()).build());
        category = categories.saveAndFlush(Category.builder().name("Test " + run).build());
        product = products.saveAndFlush(Product.builder().taxRate(new BigDecimal("19.00")).reference("T-" + run).name("Produit").category(category)
                .purchasePrice(new BigDecimal("5.000")).sellingPrice(new BigDecimal("10.000"))
                .quantity(10).minimumStock(0).build());
    }

    @AfterEach
    void deleteFixtures() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return; // Rolled back with everything else.
        }
        jdbc.update("delete from products where id = ?", product.getId());
        jdbc.update("delete from categories where id = ?", category.getId());
        jdbc.update("delete from users where id = ?", cashier.getId());
    }

    private BigDecimal total(int quantity) {
        var settings = sales.settings();
        BigDecimal net = new BigDecimal("10.000").multiply(BigDecimal.valueOf(quantity));
        return net.add(net.multiply(settings.taxRate()).movePointLeft(2)).add(settings.stampDuty());
    }

    private CreateSaleRequest request(UUID id, int quantity, BigDecimal total) {
        return new CreateSaleRequest(id, null, List.of(new SaleItemRequest(product.getId(), quantity)), null,
                List.of(new SaleTenderRequest(PaymentMethod.CASH, total, total.add(BigDecimal.TEN))), total);
    }

    private int count(String table) {
        Integer count = jdbc.queryForObject("select count(*) from " + table + " where created_by = ?", Integer.class,
                cashier.getId());
        return count == null ? 0 : count;
    }

    private Integer stock() {
        return jdbc.queryForObject("select quantity from products where id = ?", Integer.class, product.getId());
    }

    @Test
    @Transactional
    void aSaleIsPaidDeliveredAndRecordedOnce() {
        UUID id = UUID.randomUUID();
        BigDecimal total = total(3);

        SaleResponse sale = sales.sell(request(id, 3, total), cashier.getEmail());
        SaleResponse again = sales.sell(request(id, 3, total), cashier.getEmail());

        assertThat(again.invoiceNumber()).isEqualTo(sale.invoiceNumber());
        assertThat(sale.totalAmount()).isEqualByComparingTo(total);
        assertThat(sale.changeDue()).isEqualByComparingTo("10");
        assertThat(sale.walkIn()).isTrue();
        products.flush();
        assertThat(stock()).isEqualTo(7);
        assertThat(jdbc.queryForMap("select o.status, o.sale_type, i.status as invoice, i.payment_status, p.cash_received "
                + "from orders o join invoices i on i.order_id = o.id join payments p on p.invoice_id = i.id "
                + "where o.created_by = ?", cashier.getId()))
                .containsEntry("status", "DELIVERED").containsEntry("sale_type", "COUNTER")
                .containsEntry("invoice", "PAID").containsEntry("payment_status", "PAID")
                .containsEntry("cash_received", total.add(BigDecimal.TEN).setScale(3));

        assertThat(sales.findAll(cashier.getEmail(), PageRequest.of(0, 20)).content())
                .singleElement().satisfies(listed -> {
                    assertThat(listed.items()).hasSize(1);
                    assertThat(listed.payments()).extracting(p -> p.method()).containsExactly("CASH");
                });
        assertThat(sales.findAll("nobody@test.tn", PageRequest.of(0, 20)).content()).isEmpty();
    }

    @Test
    @Transactional
    void aCancelledSaleGivesBackTheStockAndTheMoney() {
        SaleResponse sale = sales.sell(request(UUID.randomUUID(), 3, total(3)), cashier.getEmail());
        BigDecimal collected = payments.findByInvoice(sale.invoiceId(), null).get(0).amount();
        assertThat(collected).isEqualByComparingTo(total(3));

        User manager = users.saveAndFlush(User.builder().firstName("Sami").lastName("Chef").email("chef-" + cashier.getEmail())
                .password("x").posPinHash(passwordEncoder.encode("4821"))
                .role(roles.findByName(RoleType.MANAGER).orElseThrow()).build());
        assertThat(sales.approvers()).extracting(approver -> approver.id()).contains(manager.getId());

        assertThatThrownBy(() -> sales.cancel(sale.id(), new CancelSaleRequest("Erreur"), cashier.getEmail()))
                .isInstanceOfSatisfying(InvalidRequestException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.APPROVAL_REQUIRED));
        assertThatThrownBy(() -> sales.cancel(sale.id(), new CancelSaleRequest("Erreur", manager.getId(), "1111"),
                cashier.getEmail())).isInstanceOfSatisfying(InvalidRequestException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.INVALID_POS_PIN));

        SaleResponse cancelled = sales.cancel(sale.id(), new CancelSaleRequest("Erreur", manager.getId(), "4821"),
                cashier.getEmail());

        assertThat(cancelled.cancelled()).isTrue();
        assertThat(cancelled.cancelApprovedBy()).isEqualTo("Sami Chef");
        products.flush();
        assertThat(stock()).isEqualTo(10);
        assertThat(invoices.paidAmount(sale.invoiceId())).isZero();
        assertThatThrownBy(() -> sales.cancel(sale.id(), new CancelSaleRequest("Erreur"), manager.getEmail()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    @Transactional
    void theSalesOfTheDayAreCountedByCashierWithoutTheCancelledOnes() {
        BigDecimal kept = sales.sell(request(UUID.randomUUID(), 2, total(2)), cashier.getEmail()).totalAmount();
        SaleResponse other = sales.sell(request(UUID.randomUUID(), 1, total(1)), cashier.getEmail());
        // A manager of the test: the CI database has no user of its own.
        User manager = users.saveAndFlush(User.builder().firstName("Sami").lastName("Chef").email("chef-" + cashier.getEmail())
                .password("x").role(roles.findByName(RoleType.MANAGER).orElseThrow()).build());
        sales.cancel(other.id(), new CancelSaleRequest("Erreur"), manager.getEmail());

        DaySalesResponse mine = sales.day(LocalDate.of(2020, 1, 1), cashier.getEmail());

        // A cashier always gets today, whatever date he asks.
        assertThat(mine.date()).isEqualTo(LocalDate.now(java.time.ZoneId.of("Africa/Tunis")));
        assertThat(mine.cashiers()).singleElement().satisfies(day -> {
            assertThat(day.cashierId()).isEqualTo(cashier.getId());
            assertThat(day.salesCount()).isEqualTo(1);
            assertThat(day.cancelledCount()).isEqualTo(1);
            assertThat(day.totalAmount()).isEqualByComparingTo(kept);
        });
        assertThat(sales.day(null, null).cashiers()).extracting(DaySalesResponse.CashierDay::cashierId)
                .contains(cashier.getId());
        assertThat(sales.day(LocalDate.of(2020, 1, 1), null).cashiers()).isEmpty();
    }

    @Test
    @Transactional
    void aDiscountedSaleIsPaidPartlyInCashAndPartlyByCard() {
        // 2 units at 10, 10 % off the line, then 5 % off the ticket: 18.000 - 0.900 = 17.100 before tax.
        var settings = sales.settings();
        BigDecimal net = new BigDecimal("17.100");
        BigDecimal total = net.add(net.multiply(settings.taxRate()).movePointLeft(2).setScale(3, java.math.RoundingMode.HALF_UP))
                .add(settings.stampDuty());
        BigDecimal card = new BigDecimal("10.000");
        BigDecimal cash = total.subtract(card);

        SaleResponse sale = sales.sell(new CreateSaleRequest(UUID.randomUUID(), null,
                List.of(new SaleItemRequest(product.getId(), 2, BigDecimal.TEN)), new BigDecimal("5"),
                List.of(new SaleTenderRequest(PaymentMethod.CASH, cash, cash.add(new BigDecimal("2"))),
                        new SaleTenderRequest(PaymentMethod.CARD, card, null)), total), cashier.getEmail());

        assertThat(sale.items().get(0).unitPrice()).isEqualByComparingTo("9.000");
        assertThat(sale.items().get(0).discountRate()).isEqualByComparingTo("10");
        assertThat(sale.discount()).isEqualByComparingTo("0.900");
        assertThat(sale.totalAmount()).isEqualByComparingTo(total);
        assertThat(sale.payments()).extracting(p -> p.method()).containsExactly("CASH", "CARD");
        assertThat(sale.changeDue()).isEqualByComparingTo("2");
        assertThat(invoices.paidAmount(sale.invoiceId())).isEqualByComparingTo(total);

        // A cashier gives at most 10 %.
        assertThatThrownBy(() -> sales.sell(new CreateSaleRequest(UUID.randomUUID(), null,
                List.of(new SaleItemRequest(product.getId(), 1, new BigDecimal("15"))), null,
                List.of(new SaleTenderRequest(PaymentMethod.CARD, BigDecimal.ONE, null)), BigDecimal.ONE),
                cashier.getEmail())).hasMessageContaining("needs a manager");
    }

    @Test
    void aFailedPaymentLeavesNothingBehind() {
        doThrow(new IllegalStateException("payment down")).when(payments).settle(any(), any(), any());

        assertThatThrownBy(() -> sales.sell(request(UUID.randomUUID(), 3, total(3)), cashier.getEmail()))
                .hasMessage("payment down");

        assertNothingRecorded();
    }

    @Test
    void aSaleWithoutEnoughStockLeavesNothingBehind() {
        assertThatThrownBy(() -> sales.sell(request(UUID.randomUUID(), 11, total(11)), cashier.getEmail()))
                .isInstanceOf(ConflictException.class).hasMessageContaining("Insufficient stock");

        assertNothingRecorded();
    }

    private void assertNothingRecorded() {
        assertThat(stock()).isEqualTo(10);
        assertThat(count("orders")).isZero();
        assertThat(count("payments")).isZero();
        assertThat(count("stock_movements")).isZero();
    }
}
