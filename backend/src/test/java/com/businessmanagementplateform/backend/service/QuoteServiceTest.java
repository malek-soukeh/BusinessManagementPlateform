package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CreateQuoteRequest;
import com.businessmanagementplateform.backend.dto.OrderItemRequest;
import com.businessmanagementplateform.backend.dto.QuoteResponse;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.entity.Quote;
import com.businessmanagementplateform.backend.entity.QuoteItem;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.CustomerStatus;
import com.businessmanagementplateform.backend.enums.ProductStatus;
import com.businessmanagementplateform.backend.enums.QuoteStatus;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.mapper.QuoteMapper;
import com.businessmanagementplateform.backend.repository.CustomerRepository;
import com.businessmanagementplateform.backend.repository.ProductRepository;
import com.businessmanagementplateform.backend.repository.QuoteRepository;
import com.businessmanagementplateform.backend.repository.UserRepository;
import com.businessmanagementplateform.backend.service.OrderService.PricedLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuoteServiceTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-11-20T10:00:00Z"), ZoneId.of("Africa/Tunis"));
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 20);
    private static final String AUTHOR = "employee@techdistrib.tn";

    @Mock
    private QuoteRepository quoteRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private OrderService orderService;

    private QuoteService service;

    @BeforeEach
    void setUp() {
        service = new QuoteService(quoteRepository, customerRepository, productRepository, userRepository,
                orderService, new QuoteMapper(), CLOCK, 30);
    }

    // ---------- fixtures ----------

    private Customer customer(CustomerStatus status) {
        return Customer.builder().id(3L).firstName("Ahmed").lastName("Ben Ali").status(status).build();
    }

    private Product product(long id, String price, ProductStatus status, int stock) {
        return Product.builder().taxRate(new BigDecimal("19.00")).id(id).reference("REF-" + id).name("Produit " + id)
                .sellingPrice(new BigDecimal(price)).quantity(stock).status(status).build();
    }

    private Quote quote(QuoteStatus status, LocalDate validUntil) {
        Quote quote = Quote.builder().id(9L).quoteNumber("DEV-2026-00009").customer(customer(CustomerStatus.ACTIVE))
                .issueDate(TODAY.minusDays(5)).validUntil(validUntil).status(status)
                .totalAmount(new BigDecimal("900.000")).taxRate(new BigDecimal("19.00"))
                .createdBy(User.builder().id(1L).email(AUTHOR).build()).build();
        quote.addItem(QuoteItem.builder().taxRate(new BigDecimal("19.00")).product(product(7L, "450.000", ProductStatus.ACTIVE, 0))
                .quantity(2).unitPrice(new BigDecimal("300.000")).subtotal(new BigDecimal("600.000")).build());
        quote.addItem(QuoteItem.builder().taxRate(new BigDecimal("19.00")).product(product(8L, "150.000", ProductStatus.ACTIVE, 10))
                .quantity(2).unitPrice(new BigDecimal("150.000")).subtotal(new BigDecimal("300.000")).build());
        return quote;
    }

    private void givenCustomerAndProducts() {
        when(customerRepository.findById(3L)).thenReturn(Optional.of(customer(CustomerStatus.ACTIVE)));
        when(productRepository.findById(7L)).thenReturn(Optional.of(product(7L, "450.000", ProductStatus.ACTIVE, 0)));
        when(productRepository.findById(8L)).thenReturn(Optional.of(product(8L, "150.000", ProductStatus.ACTIVE, 10)));
    }

    private void givenSaveReturnsTheQuote() {
        when(quoteRepository.saveAndFlush(any(Quote.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void givenLocked(Quote quote) {
        when(quoteRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(quote));
    }

    private CreateQuoteRequest request(LocalDate validUntil, String notes) {
        return new CreateQuoteRequest(3L, validUntil, notes,
                List.of(new OrderItemRequest(7L, 2), new OrderItemRequest(8L, 3)));
    }

    // ---------- extend ----------

    @Test
    void extend_opensAnExpiredQuoteAgainAtTheSamePrices() {
        Quote quote = quote(QuoteStatus.EXPIRED, TODAY.minusDays(1));
        givenLocked(quote);
        givenSaveReturnsTheQuote();

        var response = service.extend(9L, TODAY.plusDays(15), null);

        assertThat(response.status()).isEqualTo("SENT");
        assertThat(response.validUntil()).isEqualTo(TODAY.plusDays(15));
        assertThat(response.totalAmount()).isEqualByComparingTo("900");
    }

    @Test
    void extend_isRefusedForAPastDateOrADecidedQuote() {
        Quote quote = quote(QuoteStatus.EXPIRED, TODAY.minusDays(1));
        givenLocked(quote);
        assertThatThrownBy(() -> service.extend(9L, TODAY.minusDays(1), null)).isInstanceOf(ConflictException.class);

        quote.setStatus(QuoteStatus.REJECTED);
        assertThatThrownBy(() -> service.extend(9L, TODAY.plusDays(1), null)).hasMessageContaining("Cannot extend");
    }

    // ---------- create ----------

    @Test
    void create_makesADraftAtTheCurrentPricesWithTheDefaultValidity() {
        when(userRepository.findByEmail(AUTHOR)).thenReturn(Optional.of(User.builder().id(1L).email(AUTHOR).build()));
        givenCustomerAndProducts();
        when(quoteRepository.nextQuoteSequence()).thenReturn(3L);
        givenSaveReturnsTheQuote();

        QuoteResponse response = service.create(request(null, "  Livraison sous 10 jours.  "), AUTHOR);

        assertThat(response.quoteNumber()).isEqualTo("DEV-2026-00003");
        assertThat(response.status()).isEqualTo("DRAFT");
        assertThat(response.issueDate()).isEqualTo(TODAY);
        assertThat(response.validUntil()).isEqualTo(TODAY.plusDays(30));
        assertThat(response.notes()).isEqualTo("Livraison sous 10 jours.");
        assertThat(response.items()).extracting("unitPrice").containsExactly(
                new BigDecimal("450.000"), new BigDecimal("150.000"));
        // 2 × 450 + 3 × 150 = 1350; VAT 19 % = 256.5
        assertThat(response.totalAmount()).isEqualByComparingTo("1350.000");
        assertThat(response.taxRate()).isEqualByComparingTo("19");
        assertThat(response.taxAmount()).isEqualByComparingTo("256.500");
        assertThat(response.totalWithTax()).isEqualByComparingTo("1606.500");
        assertThat(response.createdBy()).isEqualTo(AUTHOR);
        assertThat(response.orderId()).isNull();
    }

    @Test
    void create_offersAProductOutOfStock() {
        when(userRepository.findByEmail(AUTHOR)).thenReturn(Optional.of(User.builder().id(1L).email(AUTHOR).build()));
        givenCustomerAndProducts();
        when(quoteRepository.nextQuoteSequence()).thenReturn(1L);
        givenSaveReturnsTheQuote();

        // Product 7 has no stock: a quote does not reserve anything.
        assertThat(service.create(request(TODAY.plusDays(10), null), AUTHOR).items()).hasSize(2);
    }

    @Test
    void create_refusesAValidityDateBeforeToday() {
        when(userRepository.findByEmail(AUTHOR)).thenReturn(Optional.of(User.builder().id(1L).email(AUTHOR).build()));
        when(customerRepository.findById(3L)).thenReturn(Optional.of(customer(CustomerStatus.ACTIVE)));

        assertThatThrownBy(() -> service.create(request(TODAY.minusDays(1), null), AUTHOR))
                .isInstanceOfSatisfying(ConflictException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.QUOTE_VALIDITY_BEFORE_ISSUE_DATE));
        verify(quoteRepository, never()).saveAndFlush(any());
    }

    @Test
    void create_refusesTheSameProductTwice() {
        when(userRepository.findByEmail(AUTHOR)).thenReturn(Optional.of(User.builder().id(1L).email(AUTHOR).build()));
        when(customerRepository.findById(3L)).thenReturn(Optional.of(customer(CustomerStatus.ACTIVE)));
        CreateQuoteRequest twice = new CreateQuoteRequest(3L, null, null,
                List.of(new OrderItemRequest(7L, 1), new OrderItemRequest(7L, 2)));

        assertThatThrownBy(() -> service.create(twice, AUTHOR))
                .isInstanceOfSatisfying(ConflictException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.DUPLICATE_QUOTE_PRODUCT));
    }

    @Test
    void create_refusesAnInactiveCustomerOrProduct() {
        when(userRepository.findByEmail(AUTHOR)).thenReturn(Optional.of(User.builder().id(1L).email(AUTHOR).build()));
        when(customerRepository.findById(3L)).thenReturn(Optional.of(customer(CustomerStatus.INACTIVE)));

        assertThatThrownBy(() -> service.create(request(null, null), AUTHOR))
                .isInstanceOfSatisfying(ConflictException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.CUSTOMER_INACTIVE));

        when(customerRepository.findById(3L)).thenReturn(Optional.of(customer(CustomerStatus.ACTIVE)));
        when(productRepository.findById(7L)).thenReturn(Optional.of(product(7L, "450.000", ProductStatus.INACTIVE, 5)));

        assertThatThrownBy(() -> service.create(request(null, null), AUTHOR))
                .isInstanceOfSatisfying(ConflictException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.PRODUCT_INACTIVE));
    }

    // ---------- update ----------

    @Test
    void update_replacesTheLinesOfADraft() {
        givenLocked(quote(QuoteStatus.DRAFT, TODAY.plusDays(10)));
        givenCustomerAndProducts();
        givenSaveReturnsTheQuote();

        QuoteResponse response = service.update(9L, request(null, null), null);

        assertThat(response.items()).extracting("quantity").containsExactly(2, 3);
        assertThat(response.totalAmount()).isEqualByComparingTo("1350.000");
        assertThat(response.validUntil()).isEqualTo(TODAY.plusDays(10));
    }

    @Test
    void update_refusesAQuoteThatWasSent() {
        givenLocked(quote(QuoteStatus.SENT, TODAY.plusDays(10)));

        assertThatThrownBy(() -> service.update(9L, request(null, null), null))
                .isInstanceOfSatisfying(ConflictException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.QUOTE_NOT_MODIFIABLE));
    }

    @Test
    void anEmployeeCannotReachTheQuoteOfAnother() {
        givenLocked(quote(QuoteStatus.DRAFT, TODAY.plusDays(10)));
        when(quoteRepository.findById(9L)).thenReturn(Optional.of(quote(QuoteStatus.DRAFT, TODAY.plusDays(10))));

        assertThatThrownBy(() -> service.update(9L, request(null, null), "other@techdistrib.tn"))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.findById(9L, "other@techdistrib.tn"))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(service.findById(9L, "EMPLOYEE@techdistrib.tn").quoteNumber()).isEqualTo("DEV-2026-00009");
    }

    // ---------- status ----------

    @ParameterizedTest(name = "{0} -> {1} allowed: {2}")
    @CsvSource({
            "DRAFT, SENT, true",
            "SENT, ACCEPTED, true",
            "SENT, REJECTED, true",
            "DRAFT, ACCEPTED, false",
            "DRAFT, REJECTED, false",
            "ACCEPTED, SENT, false",
            "ACCEPTED, REJECTED, false",
            "REJECTED, SENT, false",
            "EXPIRED, SENT, false",
            "CONVERTED, ACCEPTED, false",
            "SENT, CONVERTED, false",
            "SENT, EXPIRED, false"
    })
    void changeStatus_followsTheLifeOfAQuote(QuoteStatus from, QuoteStatus to, boolean allowed) {
        givenLocked(quote(from, TODAY.plusDays(10)));
        if (allowed) {
            givenSaveReturnsTheQuote();
            assertThat(service.changeStatus(9L, to, null).status()).isEqualTo(to.name());
        } else {
            assertThatThrownBy(() -> service.changeStatus(9L, to, null))
                    .isInstanceOfSatisfying(ConflictException.class,
                            ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.INVALID_QUOTE_TRANSITION));
        }
    }

    @Test
    void changeStatus_refusesToAcceptAnOutdatedQuote_butLetsItBeRejected() {
        givenLocked(quote(QuoteStatus.SENT, TODAY.minusDays(1)));

        assertThatThrownBy(() -> service.changeStatus(9L, QuoteStatus.ACCEPTED, null))
                .isInstanceOfSatisfying(ConflictException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.QUOTE_EXPIRED));

        givenSaveReturnsTheQuote();
        assertThat(service.changeStatus(9L, QuoteStatus.REJECTED, null).status()).isEqualTo("REJECTED");
    }

    @Test
    void aQuoteIsStillValidOnItsLastDay() {
        givenLocked(quote(QuoteStatus.SENT, TODAY));
        givenSaveReturnsTheQuote();

        assertThat(service.changeStatus(9L, QuoteStatus.ACCEPTED, null).status()).isEqualTo("ACCEPTED");
    }

    // ---------- convert ----------

    @Test
    void convert_createsAnOrderWithTheSameLinesAndPrices_forTheAuthorOfTheQuote() {
        Quote quote = quote(QuoteStatus.ACCEPTED, TODAY.plusDays(10));
        givenLocked(quote);
        Order order = Order.builder().id(12L).orderNumber("ORD-2026-00012").build();
        when(orderService.createWithPrices(3L, List.of(
                new PricedLine(7L, 2, new BigDecimal("300.000"), null, new BigDecimal("19.00")),
                new PricedLine(8L, 2, new BigDecimal("150.000"), null, new BigDecimal("19.00"))), AUTHOR)).thenReturn(order);
        givenSaveReturnsTheQuote();

        // Converted by a manager (no owner filter): the order still belongs to the employee who made the quote.
        QuoteResponse response = service.convert(9L, null);

        assertThat(response.status()).isEqualTo("CONVERTED");
        assertThat(response.orderId()).isEqualTo(12L);
        assertThat(response.orderNumber()).isEqualTo("ORD-2026-00012");
    }

    @Test
    void convert_alsoAcceptsASentQuote() {
        givenLocked(quote(QuoteStatus.SENT, TODAY.plusDays(10)));
        when(orderService.createWithPrices(anyLong(), anyList(), anyString()))
                .thenReturn(Order.builder().id(12L).orderNumber("ORD-2026-00012").build());
        givenSaveReturnsTheQuote();

        assertThat(service.convert(9L, null).status()).isEqualTo("CONVERTED");
    }

    @ParameterizedTest
    @CsvSource({"DRAFT", "REJECTED", "EXPIRED", "CONVERTED"})
    void convert_refusesAQuoteThatIsNotSentNorAccepted(QuoteStatus status) {
        givenLocked(quote(status, TODAY.plusDays(10)));

        assertThatThrownBy(() -> service.convert(9L, null))
                .isInstanceOfSatisfying(ConflictException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.QUOTE_NOT_CONVERTIBLE));
        verify(orderService, never()).createWithPrices(anyLong(), anyList(), anyString());
    }

    @Test
    void convert_acceptsAQuoteAcceptedInTime_evenAfterItsValidityDate() {
        givenLocked(quote(QuoteStatus.ACCEPTED, TODAY.minusDays(1)));
        when(orderService.createWithPrices(anyLong(), anyList(), anyString()))
                .thenReturn(Order.builder().id(12L).orderNumber("ORD-2026-00012").build());
        givenSaveReturnsTheQuote();

        assertThat(service.convert(9L, null).status()).isEqualTo("CONVERTED");
    }

    @Test
    void convert_refusesAnOutdatedQuoteThatWasNotAccepted() {
        givenLocked(quote(QuoteStatus.SENT, TODAY.minusDays(1)));

        assertThatThrownBy(() -> service.convert(9L, null))
                .isInstanceOfSatisfying(ConflictException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCode.QUOTE_EXPIRED));
        verify(orderService, never()).createWithPrices(anyLong(), anyList(), anyString());
    }

    // ---------- expiry ----------

    @Test
    void expireOutdated_flagsTheOpenQuotesPastTheirValidity() {
        Quote draft = quote(QuoteStatus.DRAFT, TODAY.minusDays(1));
        Quote sent = quote(QuoteStatus.SENT, TODAY.minusDays(3));
        when(quoteRepository.findByStatusInAndValidUntilBefore(List.of(QuoteStatus.DRAFT, QuoteStatus.SENT), TODAY))
                .thenReturn(List.of(draft, sent));

        assertThat(service.expireOutdated()).isEqualTo(2);
        assertThat(draft.getStatus()).isEqualTo(QuoteStatus.EXPIRED);
        assertThat(sent.getStatus()).isEqualTo(QuoteStatus.EXPIRED);
        verify(quoteRepository).saveAll(List.of(draft, sent));
    }

    @Test
    void expireOutdated_doesNothing_whenNoQuoteIsOutdated() {
        when(quoteRepository.findByStatusInAndValidUntilBefore(List.of(QuoteStatus.DRAFT, QuoteStatus.SENT), TODAY))
                .thenReturn(List.of());

        assertThat(service.expireOutdated()).isZero();
        verify(quoteRepository, never()).saveAll(any());
    }
}
