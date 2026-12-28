package com.businessmanagementplateform.backend;

import com.businessmanagementplateform.backend.document.CreditNotePdfService;
import com.businessmanagementplateform.backend.document.InvoicePdfService;
import com.businessmanagementplateform.backend.dto.CreateCreditNoteRequest;
import com.businessmanagementplateform.backend.dto.CreateInvoiceRequest;
import com.businessmanagementplateform.backend.dto.CreateOrderRequest;
import com.businessmanagementplateform.backend.dto.CreatePaymentRequest;
import com.businessmanagementplateform.backend.dto.CreditNoteResponse;
import com.businessmanagementplateform.backend.dto.InvoiceResponse;
import com.businessmanagementplateform.backend.dto.VatReportResponse;
import com.businessmanagementplateform.backend.dto.OrderItemRequest;
import com.businessmanagementplateform.backend.entity.Category;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.enums.PaymentMethod;
import com.businessmanagementplateform.backend.enums.RoleType;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.PaymentRepository;
import com.businessmanagementplateform.backend.repository.RoleRepository;
import com.businessmanagementplateform.backend.repository.SalesReportRepository;
import com.businessmanagementplateform.backend.service.CreditNoteService;
import com.businessmanagementplateform.backend.service.ReportService;
import com.businessmanagementplateform.backend.service.InvoiceService;
import com.businessmanagementplateform.backend.service.OrderService;
import com.businessmanagementplateform.backend.service.PaymentService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Returns and payment corrections against the real database (V22, constraints, totals). Rolled back. */
@SpringBootTest
@Transactional
class CreditNoteFlowTest {

    @Autowired
    private CreditNoteService creditNotes;
    @Autowired
    private OrderService orders;
    @Autowired
    private InvoiceService invoices;
    @Autowired
    private PaymentService payments;
    @Autowired
    private CreditNotePdfService pdfs;
    @Autowired
    private InvoicePdfService invoicePdfs;
    @Autowired
    private InvoiceRepository invoiceRepository;
    @Autowired
    private PaymentRepository paymentRepository;
    @Autowired
    private SalesReportRepository reports;
    @Autowired
    private RoleRepository roles;
    @Autowired
    private EntityManager em;
    @Autowired
    private ReportService reportService;

    /** The clock of the application (Tunis): the system one of the CI is UTC, a day behind after midnight. */
    @Autowired
    private java.time.Clock clock;

    private final String run = UUID.randomUUID().toString().substring(0, 8);
    private User manager;
    private Product product;
    private Customer customer;
    private Long orderId;
    private Long invoiceId;

    /** 3 units at 10, 1 of discount, invoiced by hand before the delivery. */
    @BeforeEach
    void setUp() {
        manager = User.builder().firstName("Manager").lastName(run).email("m-" + run + "@test.tn").password("x")
                .role(roles.findByName(RoleType.MANAGER).orElseThrow()).build();
        em.persist(manager);
        // Without e-mail: optional since V22.
        customer = Customer.builder().firstName("Sami").lastName("Test").build();
        em.persist(customer);
        Category category = Category.builder().name("Test " + run).build();
        em.persist(category);
        product = Product.builder().taxRate(new BigDecimal("19.00")).reference("T-" + run).name("Produit").category(category)
                .purchasePrice(new BigDecimal("5.000")).sellingPrice(new BigDecimal("10.000"))
                .quantity(10).minimumStock(0).build();
        em.persist(product);
        em.flush();

        orderId = orders.create(new CreateOrderRequest(customer.getId(),
                List.of(new OrderItemRequest(product.getId(), 3))), manager.getEmail()).id();
        orders.changeStatus(orderId, OrderStatus.CONFIRMED, manager.getEmail());
        orders.changeStatus(orderId, OrderStatus.SHIPPED, manager.getEmail());
        invoiceId = invoices.generate(new CreateInvoiceRequest(orderId, BigDecimal.ONE, null)).id();
        reload();
    }

    private void reload() {
        em.flush();
        em.clear();
    }

    private void deliver() {
        orders.changeStatus(orderId, OrderStatus.DELIVERED, manager.getEmail());
        reload();
    }

    private Long pay(BigDecimal amount) {
        Long id = payments.record(invoiceId, new CreatePaymentRequest(amount, PaymentMethod.CASH, null),
                manager.getEmail()).id();
        reload();
        return id;
    }

    private CreditNoteResponse giveBack(int quantity, boolean restock, PaymentMethod refund) {
        Long line = invoices.findById(invoiceId, null).items().get(0).id();
        CreditNoteResponse note = creditNotes.create(invoiceId, new CreateCreditNoteRequest("Retour", restock, refund,
                List.of(new CreateCreditNoteRequest.Item(line, quantity))), manager.getEmail());
        reload();
        return note;
    }

    private int stock() {
        return em.find(Product.class, product.getId()).getQuantity();
    }

    private void assertRefused(ErrorCode code, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConflictException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(code));
    }

    @Test
    void theInvoicePaidAtTheDeliveryIsFullyCredited() {
        deliver();
        InvoiceResponse paid = invoices.findById(invoiceId, null);
        assertThat(paid.status()).isEqualTo("PAID");
        assertThat(paid.paidAmount()).isEqualByComparingTo(paid.totalAmount());
        BigDecimal total = paid.totalAmount();

        CreditNoteResponse first = giveBack(1, true, PaymentMethod.CASH);
        assertThat(first.creditNoteNumber()).matches("AV-\\d{4}-\\d{5}");
        assertThat(first.refundAmount()).isEqualByComparingTo(first.totalAmount());
        assertThat(stock()).isEqualTo(8);
        InvoiceResponse lowered = invoices.findById(invoiceId, null);
        assertThat(lowered.totalAmount()).isEqualByComparingTo(total);
        assertThat(lowered.status()).isEqualTo("PAID");
        assertThat(lowered.items().get(0).returnedQuantity()).isEqualTo(1);
        assertRefused(ErrorCode.INVOICE_NOT_PAYABLE, () -> pay(BigDecimal.ONE));

        // Damaged goods: credited, but not put back in the stock.
        CreditNoteResponse last = giveBack(2, false, PaymentMethod.CASH);
        assertThat(stock()).isEqualTo(8);
        assertThat(first.totalAmount().add(last.totalAmount())).isEqualByComparingTo(total);
        InvoiceResponse settled = invoices.findById(invoiceId, null);
        assertThat(settled.remainingAmount()).isZero();
        assertThat(settled.status()).isEqualTo("PAID");
        assertThat(creditNotes.findByInvoice(invoiceId, null)).hasSize(2);
        assertThat(pdfs.render(invoiceId, first.id(), null).content()).isNotEmpty();
        assertThat(invoicePdfs.render(invoiceId, null).content()).isNotEmpty();

        LocalDate today = LocalDate.now(clock);
        assertThat(reports.productSales(List.of(InvoiceStatus.PAID), today.minusDays(1), today.plusDays(1)))
                .filteredOn(row -> row.productId().equals(product.getId()))
                .singleElement().satisfies(row -> assertThat(row.toString()).contains("=0"));
        assertThat(reports.customerSales(List.of(InvoiceStatus.PAID), today.minusDays(1), today.plusDays(1)))
                .filteredOn(row -> row.customerId().equals(customer.getId())).hasSize(1);
    }

    @Test
    void eachRateKeepsItsVat_onTheInvoice_theCreditNotesAndTheReport() {
        Product reduced = Product.builder().taxRate(new BigDecimal("7.00")).reference("R-" + run).name("Taux réduit")
                .category(product.getCategory()).purchasePrice(new BigDecimal("5.000")).sellingPrice(new BigDecimal("20.000"))
                .quantity(10).minimumStock(0).build();
        em.persist(reduced);
        em.flush();
        LocalDate today = LocalDate.now(clock);
        BigDecimal reducedVatBefore = vatAt("7.00", today);

        // 2 x 10.000 at 19 % and 1 x 20.000 at 7 %, 4.000 off: 2.000 on each rate.
        Long order = orders.create(new CreateOrderRequest(customer.getId(), List.of(new OrderItemRequest(product.getId(), 2),
                new OrderItemRequest(reduced.getId(), 1))), manager.getEmail()).id();
        orders.changeStatus(order, OrderStatus.CONFIRMED, manager.getEmail());
        orders.changeStatus(order, OrderStatus.SHIPPED, manager.getEmail());
        InvoiceResponse invoice = invoices.generate(new CreateInvoiceRequest(order, new BigDecimal("4"), null));
        assertThat(invoice.taxRate()).isNull();
        assertThat(invoice.taxes()).extracting(tax -> tax.rate().toPlainString(), tax -> tax.taxable().toPlainString(),
                tax -> tax.taxAmount().toPlainString())
                .containsExactly(tuple("19.00", "18.000", "3.420"), tuple("7.00", "18.000", "1.260"));
        assertThat(invoice.taxAmount()).isEqualByComparingTo("4.680");
        assertThat(invoice.totalAmount()).isEqualByComparingTo("41.680");
        assertThat(vatAt("7.00", today).subtract(reducedVatBefore)).isEqualByComparingTo("1.260");
        orders.changeStatus(order, OrderStatus.DELIVERED, manager.getEmail());
        reload();

        Long reducedLine = invoices.findById(invoice.id(), null).items().stream()
                .filter(item -> item.productId().equals(reduced.getId())).findFirst().orElseThrow().id();
        Long normalLine = invoices.findById(invoice.id(), null).items().stream()
                .filter(item -> item.productId().equals(product.getId())).findFirst().orElseThrow().id();
        CreditNoteResponse first = creditNotes.create(invoice.id(), new CreateCreditNoteRequest("Retour", true,
                PaymentMethod.CASH, List.of(new CreateCreditNoteRequest.Item(reducedLine, 1))), manager.getEmail());
        reload();
        // 20.000 back, 2.000 of discount (rounded down) and the VAT at 7 % only.
        assertThat(first.totalAmount()).isEqualByComparingTo("19.260");
        assertThat(vatAt("7.00", today)).isEqualByComparingTo(reducedVatBefore);

        CreditNoteResponse last = creditNotes.create(invoice.id(), new CreateCreditNoteRequest("Retour", true,
                PaymentMethod.CASH, List.of(new CreateCreditNoteRequest.Item(normalLine, 2))), manager.getEmail());
        reload();
        assertThat(first.totalAmount().add(last.totalAmount())).isEqualByComparingTo(invoice.totalAmount());
        assertThat(pdfs.render(invoice.id(), last.id(), null).content()).isNotEmpty();
        assertThat(invoicePdfs.render(invoice.id(), null).content()).isNotEmpty();
    }

    private BigDecimal vatAt(String rate, LocalDate day) {
        return reportService.vat(day, day).rates().stream().filter(row -> row.rate().compareTo(new BigDecimal(rate)) == 0)
                .map(VatReportResponse.Rate::taxAmount).findFirst().orElse(BigDecimal.ZERO);
    }

    @Test
    void aPaidInvoiceIsRefunded_onlyWithAMethod_andNeverBeyondTheLine() {
        deliver();
        Long payment = payments.findByInvoice(invoiceId, null).get(0).id();
        BigDecimal refundsBefore = zero(paymentRepository.sumRefunds());
        BigDecimal monthBefore = zero(paymentRepository.sumRefundsSince(Instant.now().minusSeconds(60)));

        CreditNoteResponse note = giveBack(1, true, PaymentMethod.CASH);

        assertThat(note.refundAmount()).isEqualByComparingTo(note.totalAmount());
        assertThat(invoices.findById(invoiceId, null).status()).isEqualTo("PAID");
        assertThat(zero(paymentRepository.sumRefunds()).subtract(refundsBefore)).isEqualByComparingTo(note.refundAmount());
        assertThat(zero(paymentRepository.sumRefundsSince(Instant.now().minusSeconds(60))).subtract(monthBefore))
                .isEqualByComparingTo(note.refundAmount());
        assertRefused(ErrorCode.INVOICE_HAS_REFUNDS,
                () -> payments.cancel(invoiceId, payment, "Erreur", manager.getEmail()));
        em.clear();
        assertRefused(ErrorCode.RETURN_QUANTITY_TOO_HIGH, () -> giveBack(3, true, PaymentMethod.CASH));
        em.clear();
        assertRefused(ErrorCode.REFUND_METHOD_REQUIRED, () -> giveBack(1, true, null));
    }

    @Test
    void aWrongPaymentIsCancelled_thenTheInvoiceToo() {
        assertRefused(ErrorCode.INVOICE_NOT_CREDITABLE, () -> giveBack(1, true, null));
        Long payment = pay(invoices.findById(invoiceId, null).totalAmount());
        assertRefused(ErrorCode.INVOICE_NOT_CANCELLABLE, () -> invoices.cancel(invoiceId));

        payments.cancel(invoiceId, payment, "Mauvaise facture", manager.getEmail());
        reload();

        assertThat(invoices.findById(invoiceId, null).paidAmount()).isZero();
        assertThat(payments.findByInvoice(invoiceId, null).get(0).refundReason()).isEqualTo("Mauvaise facture");
        assertThat(invoices.cancel(invoiceId).status()).isEqualTo("CANCELLED");
        assertThat(invoiceRepository.findById(invoiceId).orElseThrow().getCreditedAmount()).isZero();
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
