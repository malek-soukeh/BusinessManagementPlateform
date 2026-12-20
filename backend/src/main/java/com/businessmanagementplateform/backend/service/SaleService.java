package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.document.CompanyProperties;
import com.businessmanagementplateform.backend.dto.CreateInvoiceRequest;
import com.businessmanagementplateform.backend.dto.CreatePaymentRequest;
import com.businessmanagementplateform.backend.dto.CreateSaleRequest;
import com.businessmanagementplateform.backend.dto.OrderItemRequest;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.dto.SaleCustomerResponse;
import com.businessmanagementplateform.backend.dto.SaleResponse;
import com.businessmanagementplateform.backend.dto.SaleSettingsResponse;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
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
    private final CompanyProperties company;
    private final Clock clock;
    private final BigDecimal stampDuty;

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
                       CompanyProperties company,
                       Clock clock,
                       @Value("${app.pos.stamp-duty:1.000}") BigDecimal stampDuty) {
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
        this.company = company;
        this.clock = clock;
        this.stampDuty = stampDuty.setScale(3, RoundingMode.HALF_UP);
    }

    @Transactional
    public SaleResponse sell(CreateSaleRequest request, String userEmail) {
        if (!METHODS.contains(request.method())) {
            throw new InvalidRequestException(ErrorCode.INVALID_PARAMETER,
                    "Invalid value for parameter 'method': a counter sale is paid by CASH, CARD or CHECK");
        }

        // Locked before anything is read: two tills selling the last unit wait for each other, and the second
        // sending of a sale waits for the first one, then finds it below.
        productRepository.findAllByIdForUpdate(
                request.items().stream().map(OrderItemRequest::productId).distinct().sorted().toList());
        Optional<Order> alreadySold = orderRepository.findByClientRequestId(request.requestId())
                .filter(order -> order.getCreatedBy().getEmail().equalsIgnoreCase(userEmail));
        if (alreadySold.isPresent()) {
            return receipt(alreadySold.get());
        }

        Long customerId = request.customerId() != null ? request.customerId() : walkInCustomer().getId();
        Order order = orderService.createCounterSale(customerId, request.items(), request.requestId(), userEmail);

        // Checked before the invoice takes its number, so that a refused sale leaves no hole in the numbers.
        BigDecimal total = invoiceService.totals(order.getTotalAmount(), stampDuty).total();
        if (total.compareTo(request.expectedTotal()) != 0) {
            throw new ConflictException(ErrorCode.SALE_TOTAL_CHANGED,
                    "The total of the sale is " + total + ", not " + request.expectedTotal());
        }
        BigDecimal cashReceived = cashReceived(request, total);

        LocalDate today = LocalDate.now(clock);
        Long invoiceId = invoiceService.generate(new CreateInvoiceRequest(order.getId(), null, today), stampDuty).id();
        // Nothing to pay (free products, no stamp duty): the invoice is already settled.
        if (total.signum() > 0) {
            Long paymentId = paymentService.record(invoiceId,
                    new CreatePaymentRequest(total, request.method(), null), userEmail).id();
            paymentRepository.findById(paymentId).ifPresent(payment -> payment.setCashReceived(cashReceived));
        }
        return receipt(order);
    }

    /**
     * Cancels a sale: the goods return to the stock, the invoice is cancelled and the payment marked as
     * refunded.
     */
    @Transactional
    public SaleResponse cancel(Long id, String reason, String userEmail) {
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

    /** The latest sales first; a cashier only sees his own. */
    @Transactional(readOnly = true)
    public PageResponse<SaleResponse> findAll(String sellerEmail, Pageable pageable) {
        Page<Invoice> page = invoiceRepository.findAll(InvoiceSpecifications.counterSales(sellerEmail),
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "id")));
        if (page.isEmpty()) {
            return PageResponse.from(page.map(invoice -> saleMapper.toResponse(invoice, List.of(), null)));
        }

        Map<Long, List<OrderItem>> items = orderRepository
                .findItems(page.map(invoice -> invoice.getOrder().getId()).getContent()).stream()
                .collect(Collectors.groupingBy(item -> item.getOrder().getId()));
        Map<Long, Payment> payments = paymentRepository
                .findByInvoiceIdIn(page.map(Invoice::getId).getContent()).stream()
                .collect(Collectors.toMap(payment -> payment.getInvoice().getId(), Function.identity(), (a, b) -> a));
        return PageResponse.from(page.map(invoice -> saleMapper.toResponse(invoice,
                items.getOrDefault(invoice.getOrder().getId(), List.of()), payments.get(invoice.getId()))));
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

    public SaleSettingsResponse settings() {
        return new SaleSettingsResponse(invoiceService.taxRate(), stampDuty,
                company.name(), company.address(), company.phone(), company.taxNumber());
    }

    /** What the customer handed over, only for a payment in cash; not given: the exact amount. */
    private static BigDecimal cashReceived(CreateSaleRequest request, BigDecimal total) {
        if (request.method() != PaymentMethod.CASH) {
            return null;
        }
        if (request.cashReceived() == null) {
            return total;
        }
        if (request.cashReceived().compareTo(total) < 0) {
            throw new ConflictException(ErrorCode.CASH_RECEIVED_TOO_LOW,
                    "The cash received is less than the total: " + total);
        }
        return request.cashReceived().setScale(3, RoundingMode.HALF_UP);
    }

    private SaleResponse receipt(Order order) {
        Invoice invoice = invoiceOf(order);
        Payment payment = paymentRepository.findByInvoiceIdIn(List.of(invoice.getId())).stream()
                .findFirst().orElse(null);
        return saleMapper.toResponse(invoice, order.getItems(), payment);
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
