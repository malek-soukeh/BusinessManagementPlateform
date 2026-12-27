package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.document.CompanyProperties;
import com.businessmanagementplateform.backend.dto.CancelSaleRequest;
import com.businessmanagementplateform.backend.dto.CreateInvoiceRequest;
import com.businessmanagementplateform.backend.dto.CreateSaleRequest;
import com.businessmanagementplateform.backend.dto.InvoiceResponse;
import com.businessmanagementplateform.backend.dto.SaleCategoryResponse;
import com.businessmanagementplateform.backend.dto.SaleItemRequest;
import com.businessmanagementplateform.backend.dto.SaleTenderRequest;
import com.businessmanagementplateform.backend.dto.SaleResponse;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.Payment;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.enums.PaymentMethod;
import com.businessmanagementplateform.backend.enums.SaleType;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.InvalidRequestException;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.mapper.SaleMapper;
import com.businessmanagementplateform.backend.repository.CustomerRepository;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.OrderRepository;
import com.businessmanagementplateform.backend.repository.PaymentRepository;
import com.businessmanagementplateform.backend.repository.ProductRepository;
import com.businessmanagementplateform.backend.repository.UserRepository;
import com.businessmanagementplateform.backend.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleServiceTest {

    private static final String CASHIER = "caisse@techdistrib.tn";
    private static final UUID REQUEST = UUID.fromString("3f2b1c9e-6a51-4c0d-9f5e-0d6a4b7c8e21");
    private static final BigDecimal STAMP = new BigDecimal("1.000");
    private static final BigDecimal TOTAL = new BigDecimal("120.000");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-19T10:00:00Z"), ZoneId.of("Africa/Tunis"));
    private static final List<SaleItemRequest> ITEMS =
            List.of(new SaleItemRequest(8L, 1), new SaleItemRequest(7L, 2));
    private static final List<OrderService.PricedLine> LINES =
            List.of(new OrderService.PricedLine(8L, 1, null, null), new OrderService.PricedLine(7L, 2, null, null));

    @Mock
    private ProductRepository productRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private InvoiceRepository invoiceRepository;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private OrderService orderService;
    @Mock
    private InvoiceService invoiceService;
    @Mock
    private PaymentService paymentService;
    @Mock
    private InvoiceResponse invoiceResponse;
    @Mock
    private CurrentUser currentUser;
    @Mock
    private PosPinService posPins;

    private SaleService service;
    private final Customer walkIn = Customer.builder().id(3L).firstName("Client").lastName("comptoir").walkIn(true).build();
    private final Order order = Order.builder().id(5L).orderNumber("ORD-2026-00005").customer(walkIn)
            .totalAmount(new BigDecimal("100.000"))
            .createdBy(User.builder().firstName("Rim").lastName("Sassi").email(CASHIER).build()).build();
    private final Invoice invoice = Invoice.builder().id(9L).invoiceNumber("INV-2026-00009").order(order)
            .totalAmount(TOTAL).build();

    @BeforeEach
    void setUp() {
        service = new SaleService(productRepository, orderRepository, customerRepository, invoiceRepository,
                paymentRepository, userRepository, orderService, invoiceService, paymentService, new SaleMapper(),
                () -> new CompanyProperties("TechDistrib", null, null, null, null, null), posPins, currentUser, CLOCK, STAMP,
                new BigDecimal("10"));
    }

    private CreateSaleRequest request(PaymentMethod method, String expectedTotal, String cash) {
        return request(ITEMS, null, List.of(new SaleTenderRequest(method, new BigDecimal(expectedTotal),
                cash == null ? null : new BigDecimal(cash))), expectedTotal);
    }

    private CreateSaleRequest request(List<SaleItemRequest> items, String discountRate, List<SaleTenderRequest> tenders,
                                      String expectedTotal) {
        return new CreateSaleRequest(REQUEST, null, items, discountRate == null ? null : new BigDecimal(discountRate),
                tenders, new BigDecimal(expectedTotal));
    }

    private void givenOrderCreated() {
        when(customerRepository.findByWalkInTrue()).thenReturn(Optional.of(walkIn));
        when(orderService.createCounterSale(REQUEST, 3L, LINES, CASHIER)).thenReturn(order);
        when(invoiceService.totals(order, BigDecimal.ZERO.setScale(3), STAMP)).thenReturn(
                new InvoiceService.Totals(order.getTotalAmount(), new BigDecimal("19.000"), STAMP, TOTAL, null));
    }

    private Payment givenInvoicedAndPaid(PaymentMethod method, String cashReceived) {
        Payment payment = Payment.builder().id(4L).invoice(invoice).amount(TOTAL).method(method)
                .cashReceived(cashReceived == null ? null : new BigDecimal(cashReceived)).build();
        when(invoiceResponse.id()).thenReturn(9L);
        when(invoiceService.generate(any(CreateInvoiceRequest.class), eq(STAMP))).thenReturn(invoiceResponse);
        when(invoiceRepository.findFirstByOrderIdOrderByIdDesc(5L)).thenReturn(Optional.of(invoice));
        when(paymentRepository.findByInvoiceIdIn(List.of(9L))).thenReturn(List.of(payment));
        return payment;
    }

    @Test
    @SuppressWarnings("unchecked")
    void sell_inCash_invoicesPaysAndGivesTheChange() {
        givenOrderCreated();
        givenInvoicedAndPaid(PaymentMethod.CASH, "150");

        SaleResponse sale = service.sell(request(PaymentMethod.CASH, "120", "150"), CASHIER);

        // The products are locked in ascending order, like everywhere else.
        verify(productRepository).findAllByIdForUpdate(List.of(7L, 8L));
        verify(invoiceService).generate(new CreateInvoiceRequest(5L, null, null), STAMP);
        ArgumentCaptor<List<PaymentService.Part>> parts = ArgumentCaptor.forClass(List.class);
        verify(paymentService).settle(eq(9L), parts.capture(), eq(CASHIER));
        assertThat(parts.getValue()).containsExactly(
                new PaymentService.Part(PaymentMethod.CASH, new BigDecimal("120.000"), new BigDecimal("150.000")));
        assertThat(sale.payments()).singleElement().satisfies(part -> assertThat(part.cashReceived()).isEqualByComparingTo("150"));
        assertThat(sale.changeDue()).isEqualByComparingTo("30");
        assertThat(sale.cashierName()).isEqualTo("Rim Sassi");
        assertThat(sale.walkIn()).isTrue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void sell_inSeveralParts_withADiscountOnTheTicket() {
        when(customerRepository.findByWalkInTrue()).thenReturn(Optional.of(walkIn));
        when(orderService.createCounterSale(REQUEST, 3L, LINES, CASHIER)).thenReturn(order);
        // 5 % of 100.000 before tax.
        when(invoiceService.totals(order, new BigDecimal("5.000"), STAMP)).thenReturn(
                new InvoiceService.Totals(new BigDecimal("95.000"), new BigDecimal("18.050"), STAMP, new BigDecimal("114.050"), null));
        givenInvoicedAndPaid(PaymentMethod.CARD, null);

        service.sell(request(ITEMS, "5", List.of(new SaleTenderRequest(PaymentMethod.CARD, new BigDecimal("100"), null),
                new SaleTenderRequest(PaymentMethod.CASH, new BigDecimal("14.050"), null)), "114.050"), CASHIER);

        verify(invoiceService).generate(new CreateInvoiceRequest(5L, new BigDecimal("5.000"), null), STAMP);
        ArgumentCaptor<List<PaymentService.Part>> parts = ArgumentCaptor.forClass(List.class);
        verify(paymentService).settle(eq(9L), parts.capture(), eq(CASHIER));
        assertThat(parts.getValue()).extracting(PaymentService.Part::method).containsExactly(PaymentMethod.CARD, PaymentMethod.CASH);
        assertThat(parts.getValue().get(1).cashReceived()).isEqualByComparingTo("14.050");
    }

    @Test
    void sell_refusesPartsThatDoNotAddUpToTheTotal() {
        givenOrderCreated();

        assertConflict(ErrorCode.PAYMENTS_DO_NOT_MATCH_TOTAL, request(ITEMS, null, List.of(
                new SaleTenderRequest(PaymentMethod.CARD, new BigDecimal("100"), null),
                new SaleTenderRequest(PaymentMethod.CASH, new BigDecimal("19.999"), null)), "120"));
    }

    @Test
    void sell_refusesADiscountAboveTheLimitOfACashier_butNotOfAManager() {
        List<SaleItemRequest> discounted = List.of(new SaleItemRequest(8L, 1, new BigDecimal("15")));
        CreateSaleRequest request = request(discounted, null,
                List.of(new SaleTenderRequest(PaymentMethod.CARD, TOTAL, null)), "120");

        assertThatThrownBy(() -> service.sell(request, CASHIER)).isInstanceOfSatisfying(ConflictException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.DISCOUNT_ABOVE_LIMIT))
                .hasMessage("A discount of 15 % needs a manager: 10 % at most");
        verifyNoInteractions(orderService);

        when(currentUser.canChangeCustomerStatus()).thenReturn(true);
        assertThat(service.settings().maxDiscountRate()).isEqualByComparingTo("100");
    }

    @Test
    void sell_refusesTwoPartsInCash() {
        assertThatThrownBy(() -> service.sell(request(ITEMS, null, List.of(
                new SaleTenderRequest(PaymentMethod.CASH, new BigDecimal("60"), null),
                new SaleTenderRequest(PaymentMethod.CASH, new BigDecimal("60"), null)), "120"), CASHIER))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void sell_refusesAnotherTotalThanTheOneShown() {
        givenOrderCreated();

        assertConflict(ErrorCode.SALE_TOTAL_CHANGED, request(PaymentMethod.CASH, "119.000", null));
    }

    @Test
    void sell_refusesTooLittleCash() {
        givenOrderCreated();

        assertConflict(ErrorCode.CASH_RECEIVED_TOO_LOW, request(PaymentMethod.CASH, "120.000", "119.999"));
    }

    /** Refused before the invoice exists: no invoice number is lost. */
    private void assertConflict(ErrorCode code, CreateSaleRequest request) {
        assertThatThrownBy(() -> service.sell(request, CASHIER))
                .isInstanceOfSatisfying(ConflictException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
        verify(invoiceService, never()).generate(any(), any());
        verifyNoInteractions(paymentService);
    }

    @Test
    void sell_sentTwice_answersTheFirstSale() {
        when(orderRepository.findByClientRequestId(REQUEST)).thenReturn(Optional.of(order));
        when(invoiceRepository.findFirstByOrderIdOrderByIdDesc(5L)).thenReturn(Optional.of(invoice));
        when(paymentRepository.findByInvoiceIdIn(List.of(9L))).thenReturn(List.of());

        assertThat(service.sell(request(PaymentMethod.CASH, "120.000", null), CASHIER).invoiceNumber())
                .isEqualTo("INV-2026-00009");
        verifyNoInteractions(orderService, invoiceService, paymentService);
    }

    // ---------- cancel ----------

    private final User manager = User.builder().id(2L).firstName("Sami").lastName("Ben Ali").email("manager@techdistrib.tn").build();

    private Payment givenSoldSale() {
        when(invoiceRepository.findTopByOrderIdOrderByIdDesc(5L)).thenReturn(Optional.of(invoice));
        order.setSaleType(SaleType.COUNTER);
        order.setStatus(OrderStatus.DELIVERED);
        Payment payment = Payment.builder().id(4L).invoice(invoice).amount(TOTAL).method(PaymentMethod.CASH).build();
        when(orderRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(order));
        when(userRepository.findByEmail("manager@techdistrib.tn")).thenReturn(Optional.of(manager));
        when(invoiceRepository.findFirstByOrderIdOrderByIdDesc(5L)).thenReturn(Optional.of(invoice));
        when(paymentRepository.findByInvoiceIdIn(List.of(9L))).thenReturn(List.of(payment));
        return payment;
    }

    @Test
    void cancel_refundsThePaymentAndCancelsTheInvoice() {
        Payment payment = givenSoldSale();

        when(posPins.approve(order, manager, null, null)).thenReturn(manager);

        SaleResponse sale = service.cancel(5L, new CancelSaleRequest(" Erreur de produit "), "manager@techdistrib.tn");

        verify(orderService).cancelCounterSale(order, "manager@techdistrib.tn");
        assertThat(sale.cancelApprovedBy()).isEqualTo("Sami Ben Ali");
        assertThat(payment.getRefundedAt()).isNotNull();
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.CANCELLED);
        assertThat(sale.cancelled()).isTrue();
        assertThat(sale.cancelReason()).isEqualTo("Erreur de produit");
        assertThat(sale.cancelledAt()).isNotNull();
    }

    @Test
    void cancel_isRefusedTwiceOrForANormalOrder() {
        when(orderRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(order));
        assertThatThrownBy(() -> service.cancel(5L, new CancelSaleRequest("X"), CASHIER)).isInstanceOf(ResourceNotFoundException.class);

        order.setSaleType(SaleType.COUNTER);
        order.setStatus(OrderStatus.CANCELLED);
        assertThatThrownBy(() -> service.cancel(5L, new CancelSaleRequest("X"), CASHIER)).isInstanceOfSatisfying(ConflictException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.SALE_ALREADY_CANCELLED));
    }

    @Test
    void cancel_changesNothingWhenTheManagerDoesNotAgree() {
        order.setSaleType(SaleType.COUNTER);
        order.setStatus(OrderStatus.DELIVERED);
        when(orderRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(order));
        when(userRepository.findByEmail("manager@techdistrib.tn")).thenReturn(Optional.of(manager));
        when(invoiceRepository.findTopByOrderIdOrderByIdDesc(5L)).thenReturn(Optional.of(invoice));
        CancelSaleRequest request = new CancelSaleRequest("Erreur", 2L, "0000");
        when(posPins.approve(order, manager, 2L, "0000"))
                .thenThrow(new InvalidRequestException(ErrorCode.INVALID_POS_PIN, "Wrong PIN"));

        assertThatThrownBy(() -> service.cancel(5L, request, "manager@techdistrib.tn"))
                .isInstanceOf(InvalidRequestException.class);

        verify(orderService, never()).cancelCounterSale(any(), any());
        verify(paymentRepository, never()).findByInvoiceIdIn(any());
        assertThat(invoice.getStatus()).isNotEqualTo(InvoiceStatus.CANCELLED);
    }

    @Test
    void sell_refusesABankTransfer() {
        assertThatThrownBy(() -> service.sell(request(PaymentMethod.BANK_TRANSFER, "120.000", null), CASHIER))
                .isInstanceOf(InvalidRequestException.class);
        verifyNoInteractions(orderService, productRepository);
    }

    @Test
    void customers_needsTwoCharacters() {
        assertThat(service.customers(" a ")).isEmpty();
        verifyNoInteractions(customerRepository);
    }

    @Test
    void categories_areTheOnesWithProductsOnSale() {
        when(productRepository.findSellableCategories())
                .thenReturn(List.of(new Object[]{2L, "Boissons"}, new Object[]{1L, "Épicerie"}));

        assertThat(service.categories()).containsExactly(
                new SaleCategoryResponse(2L, "Boissons"), new SaleCategoryResponse(1L, "Épicerie"));
    }
}
