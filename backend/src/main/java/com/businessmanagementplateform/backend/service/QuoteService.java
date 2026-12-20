package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CreateQuoteRequest;
import com.businessmanagementplateform.backend.dto.OrderItemRequest;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.dto.QuoteResponse;
import com.businessmanagementplateform.backend.dto.QuoteSummaryResponse;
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
import com.businessmanagementplateform.backend.repository.QuoteSpecifications;
import com.businessmanagementplateform.backend.repository.UserRepository;
import com.businessmanagementplateform.backend.service.OrderService.PricedLine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Quotes (devis). Every role makes them; an employee only sees and handles his own (ownerEmail),
 * like his orders. An accepted quote becomes an order with the same lines and prices.
 */
@Service
public class QuoteService {

    /** Status changes made by hand; EXPIRED is set by the daily job, CONVERTED by {@link #convert}. */
    private static final Map<QuoteStatus, Set<QuoteStatus>> ALLOWED_TRANSITIONS = Map.of(
            QuoteStatus.DRAFT, Set.of(QuoteStatus.SENT),
            QuoteStatus.SENT, Set.of(QuoteStatus.ACCEPTED, QuoteStatus.REJECTED));

    private static final Set<QuoteStatus> CONVERTIBLE = Set.of(QuoteStatus.SENT, QuoteStatus.ACCEPTED);

    /** The quotes that expire when their validity date is past. */
    private static final List<QuoteStatus> OPEN = List.of(QuoteStatus.DRAFT, QuoteStatus.SENT);

    private static final Set<QuoteStatus> EXTENDABLE =
            Set.of(QuoteStatus.DRAFT, QuoteStatus.SENT, QuoteStatus.EXPIRED);

    private final QuoteRepository quoteRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final OrderService orderService;
    private final QuoteMapper quoteMapper;
    private final Clock clock;
    private final BigDecimal taxRatePercent;
    private final int validityDays;

    public QuoteService(QuoteRepository quoteRepository,
                        CustomerRepository customerRepository,
                        ProductRepository productRepository,
                        UserRepository userRepository,
                        OrderService orderService,
                        QuoteMapper quoteMapper,
                        Clock clock,
                        @Value("${app.invoice.tax-rate:19}") BigDecimal taxRatePercent,
                        @Value("${app.quote.validity-days:30}") int validityDays) {
        this.quoteRepository = quoteRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.orderService = orderService;
        this.quoteMapper = quoteMapper;
        this.clock = clock;
        this.taxRatePercent = taxRatePercent;
        this.validityDays = validityDays;
    }

    @Transactional
    public QuoteResponse create(CreateQuoteRequest request, String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        LocalDate today = LocalDate.now(clock);

        Quote quote = Quote.builder()
                .customer(getActiveCustomer(request.customerId()))
                .issueDate(today)
                .validUntil(validUntil(request.validUntil(), today, today.plusDays(validityDays)))
                .status(QuoteStatus.DRAFT)
                .taxRate(taxRatePercent)
                .notes(clean(request.notes()))
                .createdBy(user)
                .build();
        quote.setTotalAmount(fillItems(quote, request.items()));
        quote.setQuoteNumber(String.format("DEV-%d-%05d", today.getYear(), quoteRepository.nextQuoteSequence()));

        return quoteMapper.toResponse(quoteRepository.saveAndFlush(quote));
    }

    /** Only a draft can be modified: once sent, the customer has it. Prices are taken again. */
    @Transactional
    public QuoteResponse update(Long id, CreateQuoteRequest request, String ownerEmail) {
        Quote quote = getForUpdate(id, ownerEmail);
        if (quote.getStatus() != QuoteStatus.DRAFT) {
            throw new ConflictException(ErrorCode.QUOTE_NOT_MODIFIABLE,
                    "Only DRAFT quotes can be modified, current status: " + quote.getStatus());
        }

        Customer customer = getActiveCustomer(request.customerId());
        LocalDate validUntil = validUntil(request.validUntil(), quote.getIssueDate(), quote.getValidUntil());

        // Deletes must reach the database before the new rows are inserted (unique quote/product).
        quote.getItems().clear();
        quoteRepository.flush();

        quote.setCustomer(customer);
        quote.setValidUntil(validUntil);
        quote.setNotes(clean(request.notes()));
        quote.setTotalAmount(fillItems(quote, request.items()));

        return quoteMapper.toResponse(quoteRepository.saveAndFlush(quote));
    }

    @Transactional
    public QuoteResponse changeStatus(Long id, QuoteStatus newStatus, String ownerEmail) {
        Quote quote = getForUpdate(id, ownerEmail);
        QuoteStatus current = quote.getStatus();

        if (!ALLOWED_TRANSITIONS.getOrDefault(current, Set.of()).contains(newStatus)) {
            throw new ConflictException(ErrorCode.INVALID_QUOTE_TRANSITION,
                    "Cannot change quote status from " + current + " to " + newStatus);
        }
        // Sending or accepting an offer that is no longer valid makes no sense; refusing it is always possible.
        if (newStatus != QuoteStatus.REJECTED) {
            checkStillValid(quote);
        }

        quote.setStatus(newStatus);
        return quoteMapper.toResponse(quoteRepository.saveAndFlush(quote));
    }

    /**
     * Gives a new validity date to a quote still waiting for an answer. An expired quote is open again:
     * the customer may accept the same lines and prices.
     */
    @Transactional
    public QuoteResponse extend(Long id, LocalDate validUntil, String ownerEmail) {
        Quote quote = getForUpdate(id, ownerEmail);
        if (!EXTENDABLE.contains(quote.getStatus())) {
            throw new ConflictException(ErrorCode.QUOTE_NOT_EXTENDABLE,
                    "Cannot extend a quote with status " + quote.getStatus());
        }
        quote.setValidUntil(validUntil(validUntil, LocalDate.now(clock), null));
        if (quote.getStatus() == QuoteStatus.EXPIRED) {
            quote.setStatus(QuoteStatus.SENT);
        }
        return quoteMapper.toResponse(quoteRepository.saveAndFlush(quote));
    }

    /**
     * Turns a sent or accepted quote into a PENDING order with the same customer, lines and prices.
     * The order belongs to the author of the quote, so that an employee keeps seeing it.
     * A quote accepted in time stays binding: its validity date only limits a quote still waiting for an answer.
     */
    @Transactional
    public QuoteResponse convert(Long id, String ownerEmail) {
        Quote quote = getForUpdate(id, ownerEmail);
        if (!CONVERTIBLE.contains(quote.getStatus())) {
            throw new ConflictException(ErrorCode.QUOTE_NOT_CONVERTIBLE,
                    "Only SENT or ACCEPTED quotes can be turned into an order, current status: " + quote.getStatus());
        }
        if (quote.getStatus() != QuoteStatus.ACCEPTED) {
            checkStillValid(quote);
        }

        List<PricedLine> lines = quote.getItems().stream()
                .map(item -> new PricedLine(item.getProduct().getId(), item.getQuantity(), item.getUnitPrice()))
                .toList();
        Order order = orderService.createWithPrices(
                quote.getCustomer().getId(), lines, quote.getCreatedBy().getEmail());

        quote.setOrder(order);
        quote.setStatus(QuoteStatus.CONVERTED);
        return quoteMapper.toResponse(quoteRepository.saveAndFlush(quote));
    }

    @Transactional(readOnly = true)
    public PageResponse<QuoteSummaryResponse> findAll(String q, QuoteStatus status, Long customerId,
                                                      String ownerEmail, Pageable pageable) {
        return PageResponse.from(quoteRepository
                .findAll(QuoteSpecifications.search(q, status, customerId, ownerEmail), pageable)
                .map(quoteMapper::toSummary));
    }

    @Transactional(readOnly = true)
    public QuoteResponse findById(Long id, String ownerEmail) {
        return quoteMapper.toResponse(findVisible(id, ownerEmail));
    }

    /**
     * The quote, when the user may see it: an employee only his own; another one is answered
     * "not found", so that its existence is not revealed. Lazy relations need a transaction.
     */
    @Transactional(readOnly = true)
    public Quote findVisible(Long id, String ownerEmail) {
        Quote quote = quoteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Quote not found with id " + id));
        checkOwner(quote, ownerEmail);
        return quote;
    }

    /** Flags the draft and sent quotes whose validity date is past. Returns how many were flagged. */
    @Transactional
    public int expireOutdated() {
        List<Quote> outdated = quoteRepository.findByStatusInAndValidUntilBefore(OPEN, LocalDate.now(clock));
        if (outdated.isEmpty()) {
            return 0;
        }
        outdated.forEach(quote -> quote.setStatus(QuoteStatus.EXPIRED));
        quoteRepository.saveAll(outdated);
        return outdated.size();
    }

    // ---------- helpers ----------

    /** Validates the lines, adds them at the current selling prices and returns the total excluding tax. */
    private BigDecimal fillItems(Quote quote, List<OrderItemRequest> requested) {
        Set<Long> productIds = new HashSet<>();
        for (OrderItemRequest item : requested) {
            if (!productIds.add(item.productId())) {
                throw new ConflictException(ErrorCode.DUPLICATE_QUOTE_PRODUCT,
                        "Product appears more than once in the quote: " + item.productId());
            }
        }

        BigDecimal total = BigDecimal.ZERO;
        for (OrderItemRequest item : requested) {
            Product product = productRepository.findById(item.productId())
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found with id " + item.productId()));
            if (product.getStatus() != ProductStatus.ACTIVE) {
                throw new ConflictException(ErrorCode.PRODUCT_INACTIVE, "Product is inactive: " + product.getReference());
            }
            // No stock check: a quote may offer a product to be ordered from the supplier.
            BigDecimal unitPrice = product.getSellingPrice();
            BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(item.quantity()))
                    .setScale(3, RoundingMode.HALF_UP);
            quote.addItem(QuoteItem.builder()
                    .product(product)
                    .quantity(item.quantity())
                    .unitPrice(unitPrice)
                    .subtotal(subtotal)
                    .build());
            total = total.add(subtotal);
        }
        return total;
    }

    private LocalDate validUntil(LocalDate requested, LocalDate issueDate, LocalDate fallback) {
        LocalDate validUntil = requested != null ? requested : fallback;
        if (validUntil.isBefore(issueDate)) {
            throw new ConflictException(ErrorCode.QUOTE_VALIDITY_BEFORE_ISSUE_DATE,
                    "The validity date cannot be before the issue date: " + issueDate);
        }
        return validUntil;
    }

    private void checkStillValid(Quote quote) {
        if (quote.getValidUntil().isBefore(LocalDate.now(clock))) {
            throw new ConflictException(ErrorCode.QUOTE_EXPIRED,
                    "Quote " + quote.getQuoteNumber() + " expired on " + quote.getValidUntil());
        }
    }

    private Quote getForUpdate(Long id, String ownerEmail) {
        Quote quote = quoteRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Quote not found with id " + id));
        checkOwner(quote, ownerEmail);
        return quote;
    }

    private void checkOwner(Quote quote, String ownerEmail) {
        if (ownerEmail != null && !quote.getCreatedBy().getEmail().equalsIgnoreCase(ownerEmail)) {
            throw new ResourceNotFoundException("Quote not found with id " + quote.getId());
        }
    }

    private Customer getActiveCustomer(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with id " + id));
        if (customer.getStatus() != CustomerStatus.ACTIVE) {
            throw new ConflictException(ErrorCode.CUSTOMER_INACTIVE, "Customer is inactive: " + customer.getId());
        }
        return customer;
    }

    private static String clean(String notes) {
        return notes == null || notes.isBlank() ? null : notes.trim();
    }
}
