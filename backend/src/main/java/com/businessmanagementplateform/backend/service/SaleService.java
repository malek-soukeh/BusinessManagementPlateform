package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.SaleItemRequest;
import com.businessmanagementplateform.backend.dto.SaleTenderRequest;
import com.businessmanagementplateform.backend.security.CurrentUser;
import com.businessmanagementplateform.backend.document.CompanyProperties;
import com.businessmanagementplateform.backend.document.CompanySource;
import com.businessmanagementplateform.backend.dto.CreateInvoiceRequest;
import com.businessmanagementplateform.backend.dto.CreateSaleRequest;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.dto.SaleCategoryResponse;
import com.businessmanagementplateform.backend.dto.SaleCustomerResponse;
import com.businessmanagementplateform.backend.dto.SaleResponse;
import com.businessmanagementplateform.backend.dto.SaleSettingsResponse;
import com.businessmanagementplateform.backend.dto.CancelSaleRequest;
import com.businessmanagementplateform.backend.dto.SaleApproverResponse;
import com.businessmanagementplateform.backend.dto.DaySalesResponse;
import java.time.LocalDate;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.entity.OrderItem;
import com.businessmanagementplateform.backend.entity.Payment;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.CustomerStatus;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.enums.PaymentMethod;
import com.businessmanagementplateform.backend.enums.PaymentStatus;
import com.businessmanagementplateform.backend.enums.SaleType;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.InvalidRequestException;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.mapper.SaleMapper;
import com.businessmanagementplateform.backend.repository.CustomerRepository;
import com.businessmanagementplateform.backend.repository.CustomerSpecifications;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.InvoiceSpecifications;
import com.businessmanagementplateform.backend.repository.OrderRepository;
import com.businessmanagementplateform.backend.repository.PaymentRepository;
import com.businessmanagementplateform.backend.repository.ProductRepository;
import com.businessmanagementplateform.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Sales at the counter. One call does what takes six for a normal order: order, stock, delivery, invoice and
 * payment, in a single transaction. When a step is refused, nothing is recorded.
 */
@Service
public class SaleService {

    /** Money the cashier has in hand when the customer leaves; a bank transfer is not. */
    private static final Set<PaymentMethod> METHODS =
            Set.of(PaymentMethod.CASH, PaymentMethod.CARD, PaymentMethod.CHECK);

    /** ".invalid" is reserved: no e-mail can ever be sent to it. */
    private static final String WALK_IN_EMAIL = "client-comptoir@local.invalid";

    private static final int CUSTOMER_SUGGESTIONS = 8;

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100).setScale(2);

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final OrderService orderService;
    private final InvoiceService invoiceService;
    private final PaymentService paymentService;
    private final SaleMapper saleMapper;
    private final CompanySource companySource;
    private final PosPinService posPins;
    private final CurrentUser currentUser;
    private final Clock clock;
    private final BigDecimal stampDuty;
    private final BigDecimal maxCashierDiscount;

    public SaleService(ProductRepository productRepository,
                       OrderRepository orderRepository,
                       CustomerRepository customerRepository,
                       InvoiceRepository invoiceRepository,
                       PaymentRepository paymentRepository,
                       UserRepository userRepository,
                       OrderService orderService,
                       InvoiceService invoiceService,
                       PaymentService paymentService,
                       SaleMapper saleMapper,
                       CompanySource companySource,
                       PosPinService posPins,
                       CurrentUser currentUser,
                       Clock clock,
                       @Value("${app.pos.stamp-duty:1.000}") BigDecimal stampDuty,
                       @Value("${app.pos.max-discount-rate:10}") BigDecimal maxCashierDiscount) {
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.orderService = orderService;
        this.invoiceService = invoiceService;
        this.paymentService = paymentService;
        this.saleMapper = saleMapper;
        this.companySource = companySource;
        this.posPins = posPins;
        this.currentUser = currentUser;
        this.clock = clock;
        this.stampDuty = stampDuty.setScale(3, RoundingMode.HALF_UP);
        this.maxCashierDiscount = maxCashierDiscount.setScale(2, RoundingMode.HALF_UP);
    }

    @Transactional
    public SaleResponse sell(CreateSaleRequest request, String userEmail) {
        checkTenders(request.tenders());
        checkDiscounts(request);

        // Locked before anything is read: two tills selling the last unit wait for each other, and the second
        // sending of a sale waits for the first one, then finds it below.
        productRepository.findAllByIdForUpdate(
                request.items().stream().map(SaleItemRequest::productId).distinct().sorted().toList());
        Optional<Order> alreadySold = orderRepository.findByClientRequestId(request.requestId())
                .filter(order -> order.getCreatedBy().getEmail().equalsIgnoreCase(userEmail));
        if (alreadySold.isPresent()) {
            return receipt(alreadySold.get());
        }

        Long customerId = request.customerId() != null ? request.customerId() : walkInCustomer().getId();
        Order order = orderService.createCounterSale(request.requestId(), customerId, request.items().stream()
                .map(item -> new OrderService.PricedLine(item.productId(), item.quantity(), null, item.discountRate()))
                .toList(), userEmail);

        // Checked before the invoice takes its number, so that a refused sale leaves no hole in the numbers.
        BigDecimal discount = ticketDiscount(order.getTotalAmount(), request.discountRate());
        BigDecimal total = invoiceService.totals(order, discount, stampDuty).total();
        if (total.compareTo(request.expectedTotal()) != 0) {
            throw new ConflictException(ErrorCode.SALE_TOTAL_CHANGED,
                    "The total of the sale is " + total + ", not " + request.expectedTotal());
        }
        List<PaymentService.Part> parts = parts(request.tenders(), total);

        Long invoiceId = invoiceService.generate(new CreateInvoiceRequest(order.getId(),
                discount.signum() == 0 ? null : discount, null), stampDuty).id();
        // Nothing to pay (free products, no stamp duty): the invoice is already settled.
        if (total.signum() > 0) {
            paymentService.settle(invoiceId, parts, userEmail);
        }
        return receipt(order);
    }

    /**
     * Cancels a sale: the goods return to the stock, the invoice is cancelled and the payment marked as
     * refunded. A cashier only cancels his own sales of the day, with the PIN of a manager (D54).
     */
    @Transactional
    public SaleResponse cancel(Long id, CancelSaleRequest request, String userEmail) {
        String reason = request.reason();
        Order order = orderRepository.findByIdForUpdate(id)
                .filter(found -> found.getSaleType() == SaleType.COUNTER)
                .orElseThrow(() -> new ResourceNotFoundException("Sale not found with id " + id));
        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new ConflictException(ErrorCode.SALE_ALREADY_CANCELLED,
                    "The sale is already cancelled: " + order.getOrderNumber());
        }
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Invoice invoice = invoiceRepository.findTopByOrderIdOrderByIdDesc(order.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found for order " + order.getOrderNumber()));
        if (invoice.getCreditedAmount().signum() > 0) {
            throw new ConflictException(ErrorCode.INVOICE_HAS_CREDIT_NOTES,
                    "Cannot cancel an invoice that has credit notes: " + invoice.getInvoiceNumber());
        }
        order.setCancelApprovedBy(posPins.approve(order, user, request.approverId(), request.approverPin()));

        for (Payment payment : paymentRepository.findByInvoiceIdIn(List.of(invoice.getId()))) {
            payment.setRefundedAt(Instant.now(clock));
            payment.setRefundedBy(user);
            payment.setRefundReason(reason.trim());
        }
        orderService.cancelCounterSale(order, userEmail);
        invoice.setStatus(InvoiceStatus.CANCELLED);
        invoice.setPaymentStatus(PaymentStatus.UNPAID);
        invoiceRepository.saveAndFlush(invoice);
        return receipt(order);
    }

    /** The managers a cashier can ask to agree to a cancellation (D54). */
    @Transactional(readOnly = true)
    public List<SaleApproverResponse> approvers() {
        return posPins.approvers();
    }

    /**
     * The sales of a day by cashier (D54): today unless another day is asked; a cashier only sees his own, of
     * today. The cash to hold is the total of the sales that are not cancelled, the payments being in cash only.
     */
    @Transactional(readOnly = true)
    public DaySalesResponse day(LocalDate requested, String sellerEmail) {
        LocalDate date = requested == null || sellerEmail != null ? LocalDate.now(clock) : requested;
        Instant from = date.atStartOfDay(clock.getZone()).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        List<Invoice> invoices = invoiceRepository.findAll(InvoiceSpecifications.counterSales(sellerEmail)
                .and(InvoiceSpecifications.soldBetween(from, to)), Sort.by("id"));

        Map<User, List<Invoice>> bySeller = invoices.stream().collect(Collectors.groupingBy(
                invoice -> invoice.getOrder().getCreatedBy(), java.util.LinkedHashMap::new, Collectors.toList()));
        List<DaySalesResponse.CashierDay> cashiers = bySeller.entrySet().stream()
                .map(entry -> cashierDay(entry.getKey(), entry.getValue()))
                .sorted(java.util.Comparator.comparing(DaySalesResponse.CashierDay::cashierName))
                .toList();
        return new DaySalesResponse(date,
                cashiers.stream().mapToInt(DaySalesResponse.CashierDay::salesCount).sum(),
                cashiers.stream().mapToInt(DaySalesResponse.CashierDay::cancelledCount).sum(),
                cashiers.stream().map(DaySalesResponse.CashierDay::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add)
                        .setScale(3, RoundingMode.HALF_UP),
                cashiers);
    }

    private static DaySalesResponse.CashierDay cashierDay(User seller, List<Invoice> invoices) {
        List<Invoice> kept = invoices.stream().filter(invoice -> invoice.getStatus() != InvoiceStatus.CANCELLED).toList();
        BigDecimal total = kept.stream().map(Invoice::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new DaySalesResponse.CashierDay(seller.getId(), seller.getFirstName() + " " + seller.getLastName(),
                kept.size(), invoices.size() - kept.size(), total.setScale(3, RoundingMode.HALF_UP));
    }

    /** The latest sales first; a cashier only sees his own. */
    @Transactional(readOnly = true)
    public PageResponse<SaleResponse> findAll(String sellerEmail, Pageable pageable) {
        Page<Invoice> page = invoiceRepository.findAll(InvoiceSpecifications.counterSales(sellerEmail),
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "id")));
        if (page.isEmpty()) {
            return PageResponse.from(page.map(invoice -> saleMapper.toResponse(invoice, List.of(), List.of())));
        }

        Map<Long, List<OrderItem>> items = orderRepository
                .findItems(page.map(invoice -> invoice.getOrder().getId()).getContent()).stream()
                .collect(Collectors.groupingBy(item -> item.getOrder().getId()));
        Map<Long, List<Payment>> payments = paymentRepository
                .findByInvoiceIdIn(page.map(Invoice::getId).getContent()).stream()
                .collect(Collectors.groupingBy(payment -> payment.getInvoice().getId()));
        return PageResponse.from(page.map(invoice -> saleMapper.toResponse(invoice,
                items.getOrDefault(invoice.getOrder().getId(), List.of()),
                payments.getOrDefault(invoice.getId(), List.of()))));
    }

    /** The active customers matching the search, for an invoice in their name. */
    @Transactional(readOnly = true)
    public List<SaleCustomerResponse> customers(String q) {
        if (q == null || q.trim().length() < 2) {
            return List.of();
        }
        return customerRepository.findAll(CustomerSpecifications.search(q, CustomerStatus.ACTIVE),
                        PageRequest.of(0, CUSTOMER_SUGGESTIONS, Sort.by("firstName", "lastName"))).stream()
                .filter(customer -> !customer.isWalkIn())
                .map(saleMapper::toCustomer)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SaleCategoryResponse> categories() {
        return productRepository.findSellableCategories().stream()
                .map(row -> new SaleCategoryResponse((Long) row[0], (String) row[1]))
                .toList();
    }

    public SaleSettingsResponse settings() {
        CompanyProperties company = companySource.current();
        return new SaleSettingsResponse(invoiceService.taxRate(), stampDuty, maxDiscount(),
                company.name(), company.address(), company.phone(), company.taxNumber());
    }

    /** The highest discount the connected user may give, in percent. */
    private BigDecimal maxDiscount() {
        return currentUser.canChangeCustomerStatus() ? HUNDRED : maxCashierDiscount;
    }

    /** At most one part in cash, by CASH, CARD or CHECK only. */
    private static void checkTenders(List<SaleTenderRequest> tenders) {
        for (SaleTenderRequest tender : tenders) {
            if (!METHODS.contains(tender.method())) {
                throw new InvalidRequestException(ErrorCode.INVALID_PARAMETER,
                        "Invalid value for parameter 'method': a counter sale is paid by CASH, CARD or CHECK");
            }
        }
        if (tenders.stream().filter(tender -> tender.method() == PaymentMethod.CASH).count() > 1) {
            throw new InvalidRequestException(ErrorCode.INVALID_PARAMETER,
                    "Invalid value for parameter 'tenders': at most one part in cash");
        }
    }

    private void checkDiscounts(CreateSaleRequest request) {
        BigDecimal max = maxDiscount();
        java.util.stream.Stream.concat(request.items().stream().map(SaleItemRequest::discountRate),
                        java.util.stream.Stream.of(request.discountRate()))
                .filter(java.util.Objects::nonNull)
                .filter(rate -> rate.compareTo(max) > 0)
                .findFirst()
                .ifPresent(rate -> {
                    throw new ConflictException(ErrorCode.DISCOUNT_ABOVE_LIMIT, "A discount of "
                            + rate.stripTrailingZeros().toPlainString() + " % needs a manager: "
                            + max.stripTrailingZeros().toPlainString() + " % at most");
                });
    }

    /** The discount on the whole ticket, before tax. */
    private static BigDecimal ticketDiscount(BigDecimal subtotal, BigDecimal rate) {
        if (rate == null || rate.signum() == 0) {
            return BigDecimal.ZERO.setScale(3);
        }
        return subtotal.multiply(rate).divide(HUNDRED, 3, RoundingMode.HALF_UP);
    }

    /** The parts must add up to the total; the cash handed over covers at least the part in cash. */
    private static List<PaymentService.Part> parts(List<SaleTenderRequest> tenders, BigDecimal total) {
        BigDecimal sum = tenders.stream().map(tender -> tender.amount().setScale(3, RoundingMode.HALF_UP))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(total) != 0) {
            throw new ConflictException(ErrorCode.PAYMENTS_DO_NOT_MATCH_TOTAL,
                    "The payments add up to " + sum + ", not the total " + total);
        }
        return tenders.stream().map(tender -> {
            BigDecimal amount = tender.amount().setScale(3, RoundingMode.HALF_UP);
            if (tender.method() != PaymentMethod.CASH) {
                return new PaymentService.Part(tender.method(), amount, null);
            }
            if (tender.cashReceived() == null) {
                return new PaymentService.Part(tender.method(), amount, amount);
            }
            if (tender.cashReceived().compareTo(amount) < 0) {
                throw new ConflictException(ErrorCode.CASH_RECEIVED_TOO_LOW,
                        "The cash received is less than the total: " + amount);
            }
            return new PaymentService.Part(tender.method(), amount, tender.cashReceived().setScale(3, RoundingMode.HALF_UP));
        }).toList();
    }

    private SaleResponse receipt(Order order) {
        Invoice invoice = invoiceOf(order);
        return saleMapper.toResponse(invoice, order.getItems(),
                paymentRepository.findByInvoiceIdIn(List.of(invoice.getId())));
    }

    private Invoice invoiceOf(Order order) {
        return invoiceRepository.findFirstByOrderIdOrderByIdDesc(order.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found for order " + order.getOrderNumber()));
    }

    /** Created at the first anonymous sale; a unique index keeps it single. */
    private Customer walkInCustomer() {
        return customerRepository.findByWalkInTrue().orElseGet(() -> customerRepository.saveAndFlush(
                Customer.builder().firstName("Client").lastName("comptoir").email(WALK_IN_EMAIL).walkIn(true).build()));
    }
}
