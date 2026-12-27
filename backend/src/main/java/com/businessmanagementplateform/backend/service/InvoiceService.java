package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CreateInvoiceRequest;
import com.businessmanagementplateform.backend.dto.InvoiceResponse;
import com.businessmanagementplateform.backend.dto.InvoiceSummaryResponse;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.enums.PaymentStatus;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.mapper.InvoiceMapper;
import com.businessmanagementplateform.backend.repository.InvoicePaidAmount;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.InvoiceSpecifications;
import com.businessmanagementplateform.backend.repository.OrderRepository;
import com.businessmanagementplateform.backend.repository.PaymentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class InvoiceService {

    private static final Set<OrderStatus> INVOICEABLE_STATUSES =
            Set.of(OrderStatus.CONFIRMED, OrderStatus.SHIPPED, OrderStatus.DELIVERED);

    private final InvoiceRepository invoiceRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final InvoiceMapper invoiceMapper;
    private final Clock clock;
    private final BigDecimal taxRatePercent;
    private final BigDecimal stampDuty;

    public InvoiceService(InvoiceRepository invoiceRepository,
                          OrderRepository orderRepository,
                          PaymentRepository paymentRepository,
                          InvoiceMapper invoiceMapper,
                          Clock clock,
                          @Value("${app.invoice.tax-rate:19}") BigDecimal taxRatePercent,
                          @Value("${app.invoice.stamp-duty:1.000}") BigDecimal stampDuty) {
        this.invoiceRepository = invoiceRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.invoiceMapper = invoiceMapper;
        this.clock = clock;
        this.taxRatePercent = taxRatePercent;
        this.stampDuty = stampDuty.setScale(3, RoundingMode.HALF_UP);
    }

    /** The amounts of an invoice, all with 3 decimals, and its VAT by rate. */
    public record Totals(BigDecimal taxable, BigDecimal tax, BigDecimal stampDuty, BigDecimal total, Vat.Breakdown vat) {
    }

    /** VAT by rate and total of the lines of an order, less a discount on the whole (D50). */
    public Totals totals(Order order, BigDecimal discount, BigDecimal stamp) {
        Vat.Breakdown vat = Vat.of(order.getItems().stream()
                .map(item -> new Vat.Base(item.getTaxRate(), item.getSubtotal())).toList(), discount);
        BigDecimal taxable = vat.taxable();
        BigDecimal tax = vat.tax();
        BigDecimal stampAmount = stamp.setScale(3, RoundingMode.HALF_UP);
        return new Totals(taxable, tax, stampAmount, taxable.add(tax).add(stampAmount), vat);
    }

    public BigDecimal stampDuty() {
        return stampDuty;
    }

    /** The rate a new product gets unless another one is chosen. */
    public BigDecimal taxRate() {
        return taxRatePercent;
    }

    @Transactional
    public InvoiceResponse generate(CreateInvoiceRequest request) {
        return generate(request, stampDuty);
    }

    /**
     * Creates the invoice of an order that has just been delivered, without discount, paid at the delivery.
     * Nothing happens when a manager already invoiced the order (paid in advance).
     */
    @Transactional
    public void generateAutomatically(Order order) {
        if (order.getStatus() == OrderStatus.DELIVERED
                && !invoiceRepository.existsByOrderIdAndStatusNot(order.getId(), InvoiceStatus.CANCELLED)) {
            generate(new CreateInvoiceRequest(order.getId(), null, null));
        }
    }

    /** Same as {@link #generate(CreateInvoiceRequest)} with another stamp duty (sales at the counter). */
    @Transactional
    public InvoiceResponse generate(CreateInvoiceRequest request, BigDecimal stamp) {
        Order order = orderRepository.findByIdForUpdate(request.orderId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Order not found with id " + request.orderId()));

        if (!INVOICEABLE_STATUSES.contains(order.getStatus())) {
            throw new ConflictException(ErrorCode.ORDER_NOT_INVOICEABLE, "Cannot invoice an order with status " + order.getStatus()
                    + ": it must be CONFIRMED, SHIPPED or DELIVERED");
        }
        // A cancelled invoice does not block a new one: only an active invoice makes the order "already invoiced".
        if (invoiceRepository.existsByOrderIdAndStatusNot(order.getId(), InvoiceStatus.CANCELLED)) {
            throw new ConflictException(ErrorCode.ORDER_ALREADY_INVOICED, "Order already invoiced: " + order.getOrderNumber());
        }

        BigDecimal subtotal = order.getTotalAmount().setScale(3, RoundingMode.HALF_UP);
        BigDecimal discount = request.discount() == null
                ? BigDecimal.ZERO.setScale(3)
                : request.discount().setScale(3, RoundingMode.HALF_UP);
        if (discount.compareTo(subtotal) > 0) {
            throw new ConflictException(ErrorCode.DISCOUNT_EXCEEDS_TOTAL, "Discount cannot exceed the order total: " + subtotal);
        }

        LocalDate issueDate = LocalDate.now(clock);
        // Paid at once: nothing is ever due later.
        LocalDate dueDate = issueDate;

        Totals totals = totals(order, discount, stamp);
        BigDecimal total = totals.total();
        // A zero-amount invoice (100 % discount) can never receive a payment: it is settled at creation.
        boolean settled = total.signum() == 0;
        Invoice invoice = Invoice.builder()
                .invoiceNumber(String.format("INV-%d-%05d", issueDate.getYear(),
                        invoiceRepository.nextInvoiceSequence()))
                .order(order)
                .issueDate(issueDate)
                .dueDate(dueDate)
                .subtotal(subtotal)
                .taxAmount(totals.tax())
                .discount(discount)
                .taxRate(totals.vat().singleRate())
                .taxes(new ArrayList<>(totals.vat().lines()))
                .stampDuty(totals.stampDuty())
                .totalAmount(total)
                .status(settled ? InvoiceStatus.PAID : InvoiceStatus.ISSUED)
                .paymentStatus(settled ? PaymentStatus.PAID : PaymentStatus.UNPAID)
                .build();

        // A new invoice has no payment yet.
        return invoiceMapper.toResponse(invoiceRepository.saveAndFlush(invoice), BigDecimal.ZERO);
    }

    @Transactional(readOnly = true)
    public PageResponse<InvoiceSummaryResponse> findAll(String q, InvoiceStatus status,
                                                        PaymentStatus paymentStatus,
                                                        String ownerEmail, Pageable pageable) {
        Page<Invoice> page = invoiceRepository.findAll(
                InvoiceSpecifications.search(q, status, paymentStatus, ownerEmail), pageable);

        // One aggregated query for the whole page, not one query per invoice.
        Map<Long, BigDecimal> paidByInvoice = paidAmounts(
                page.getContent().stream().map(Invoice::getId).toList());

        return PageResponse.from(page.map(
                invoice -> invoiceMapper.toSummary(invoice, paidByInvoice.get(invoice.getId()))));
    }

    @Transactional(readOnly = true)
    public InvoiceResponse findById(Long id, String ownerEmail) {
        Invoice invoice = findVisible(id, ownerEmail);
        return invoiceMapper.toResponse(invoice, paidAmount(id));
    }

    /**
     * The invoice, when the user may see it: with an owner filter (employee), only an invoice of one of
     * his orders; another one is answered "not found", so that its existence is not revealed.
     * To be called inside a transaction: the order, its lines and its customer are loaded lazily.
     */
    @Transactional(readOnly = true)
    public Invoice findVisible(Long id, String ownerEmail) {
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found with id " + id));

        if (ownerEmail != null
                && !invoice.getOrder().getCreatedBy().getEmail().equalsIgnoreCase(ownerEmail)) {
            throw new ResourceNotFoundException("Invoice not found with id " + id);
        }
        return invoice;
    }

    /** Sum of the payments of one invoice, 0 when it has none. */
    @Transactional(readOnly = true)
    public BigDecimal paidAmount(Long invoiceId) {
        BigDecimal paid = paidAmounts(List.of(invoiceId)).get(invoiceId);
        return (paid == null ? BigDecimal.ZERO : paid).setScale(3, RoundingMode.HALF_UP);
    }

    @Transactional
    public InvoiceResponse cancel(Long id) {
        Invoice invoice = invoiceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found with id " + id));

        if (invoice.getStatus() != InvoiceStatus.ISSUED) {
            throw new ConflictException(ErrorCode.INVOICE_NOT_CANCELLABLE, "Cannot cancel an invoice with status " + invoice.getStatus());
        }
        if (invoice.getPaymentStatus() != PaymentStatus.UNPAID) {
            throw new ConflictException(ErrorCode.INVOICE_HAS_PAYMENTS,
                    "Cannot cancel an invoice that already has payments: " + invoice.getInvoiceNumber());
        }

        if (invoice.getCreditedAmount().signum() > 0) {
            throw new ConflictException(ErrorCode.INVOICE_HAS_CREDIT_NOTES,
                    "Cannot cancel an invoice that has credit notes: " + invoice.getInvoiceNumber());
        }

        invoice.setStatus(InvoiceStatus.CANCELLED);
        // Only an unpaid invoice can be cancelled, so there is nothing paid to report.
        return invoiceMapper.toResponse(invoiceRepository.saveAndFlush(invoice), BigDecimal.ZERO);
    }

    /** Sum of the payments per invoice id; an invoice without payment is absent from the map. */
    private Map<Long, BigDecimal> paidAmounts(Collection<Long> invoiceIds) {
        if (invoiceIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, BigDecimal> result = new HashMap<>();
        for (InvoicePaidAmount row : paymentRepository.sumAmountByInvoiceIds(invoiceIds)) {
            result.put(row.getInvoiceId(), row.getPaidAmount());
        }
        return result;
    }
}
