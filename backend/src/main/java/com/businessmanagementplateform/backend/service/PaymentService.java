package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.enums.PaymentMethod;
import com.businessmanagementplateform.backend.enums.SaleType;
import java.time.LocalDate;
import com.businessmanagementplateform.backend.dto.CreatePaymentRequest;
import com.businessmanagementplateform.backend.dto.PaymentResponse;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Payment;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.PaymentStatus;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.mapper.PaymentMapper;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.PaymentRepository;
import com.businessmanagementplateform.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final Set<InvoiceStatus> PAYABLE_STATUSES =
            Set.of(InvoiceStatus.ISSUED);

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final PaymentMapper paymentMapper;
    private final Clock clock;

    /** A part of a payment made at once in several ways. */
    public record Part(PaymentMethod method, BigDecimal amount, BigDecimal cashReceived) {
    }

    /**
     * Settles a new invoice at the counter in one or several parts, which must add up to all that is left to pay.
     */
    @Transactional
    public List<Payment> settle(Long invoiceId, List<Part> parts, String userEmail) {
        Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found with id " + invoiceId));
        if (!PAYABLE_STATUSES.contains(invoice.getStatus())) {
            throw new ConflictException(ErrorCode.INVOICE_NOT_PAYABLE,
                    "Cannot register a payment on an invoice with status " + invoice.getStatus());
        }
        BigDecimal remaining = invoice.getNetTotal().subtract(paidAmount(invoiceId));
        BigDecimal sum = parts.stream().map(part -> part.amount().setScale(3, RoundingMode.HALF_UP))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(remaining) != 0) {
            throw new ConflictException(ErrorCode.PAYMENT_MUST_SETTLE, "A payment must settle the invoice: " + remaining
                    + " left on invoice " + invoice.getInvoiceNumber());
        }
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Instant now = Instant.now(clock);
        List<Payment> saved = new java.util.ArrayList<>();
        for (Part part : parts) {
            if (part.amount().signum() == 0) {
                continue;
            }
            saved.add(paymentRepository.saveAndFlush(Payment.builder()
                    .invoice(invoice)
                    .amount(part.amount().setScale(3, RoundingMode.HALF_UP))
                    .method(part.method())
                    .cashReceived(part.cashReceived())
                    .paymentDate(now)
                    .createdBy(user)
                    .build()));
        }
        invoice.setPaymentStatus(PaymentStatus.PAID);
        invoice.setStatus(InvoiceStatus.PAID);
        invoiceRepository.saveAndFlush(invoice);
        return saved;
    }

    @Transactional
    public PaymentResponse record(Long invoiceId, CreatePaymentRequest request, String userEmail) {
        // The row lock serializes simultaneous payments on the same invoice.
        Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found with id " + invoiceId));

        if (!PAYABLE_STATUSES.contains(invoice.getStatus())) {
            throw new ConflictException(ErrorCode.INVOICE_NOT_PAYABLE,
                    "Cannot register a payment on an invoice with status " + invoice.getStatus());
        }

        BigDecimal amount = request.amount().setScale(3, RoundingMode.HALF_UP);
        BigDecimal remaining = invoice.getNetTotal().subtract(paidAmount(invoiceId));
        // Paid at once and in full: no part is ever left for later.
        if (amount.compareTo(remaining) != 0) {
            throw new ConflictException(ErrorCode.PAYMENT_MUST_SETTLE, "A payment must settle the invoice: " + remaining
                    + " left on invoice " + invoice.getInvoiceNumber());
        }

        Instant paymentDate = request.paymentDate() != null ? request.paymentDate() : Instant.now(clock);
        // Compared by day: the invoice has no time.
        if (paymentDate.atZone(clock.getZone()).toLocalDate().isBefore(invoice.getIssueDate())) {
            throw new ConflictException(ErrorCode.PAYMENT_BEFORE_INVOICE,
                    "Payment date cannot be before the issue date of the invoice: " + invoice.getIssueDate());
        }

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Payment payment = paymentRepository.saveAndFlush(Payment.builder()
                .invoice(invoice)
                .amount(amount)
                .method(request.method())
                .paymentDate(paymentDate)
                .createdBy(user)
                .build());

        boolean settled = amount.compareTo(remaining) == 0;
        invoice.setPaymentStatus(settled ? PaymentStatus.PAID : PaymentStatus.PARTIALLY_PAID);
        if (settled) {
            invoice.setStatus(InvoiceStatus.PAID);
        }
        invoiceRepository.saveAndFlush(invoice);

        return paymentMapper.toResponse(payment);
    }

    /**
     * Corrects a payment recorded by mistake: it is kept, marked as cancelled with the reason, and no longer
     * counts. The invoice can be paid (or cancelled) again.
     */
    @Transactional
    public PaymentResponse cancel(Long invoiceId, Long paymentId, String reason, String userEmail) {
        Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found with id " + invoiceId));
        Payment payment = paymentRepository.findById(paymentId)
                .filter(found -> found.getInvoice().getId().equals(invoiceId))
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id " + paymentId));

        if (payment.getRefundedAt() != null) {
            throw new ConflictException(ErrorCode.PAYMENT_ALREADY_CANCELLED, "The payment is already cancelled");
        }
        if (invoice.getOrder().getSaleType() == SaleType.COUNTER) {
            throw new ConflictException(ErrorCode.PAYMENT_OF_COUNTER_SALE,
                    "The payment of a counter sale cannot be cancelled: cancel the sale");
        }
        if (invoice.getRefundedAmount().signum() > 0) {
            throw new ConflictException(ErrorCode.INVOICE_HAS_REFUNDS,
                    "A credit note already gave money back on invoice " + invoice.getInvoiceNumber());
        }
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        payment.setRefundedAt(Instant.now(clock));
        payment.setRefundedBy(user);
        payment.setRefundReason(reason.trim());
        paymentRepository.saveAndFlush(payment);

        invoice.refreshPaymentState(paidAmount(invoiceId), LocalDate.now(clock));
        invoiceRepository.saveAndFlush(invoice);
        return paymentMapper.toResponse(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> findByInvoice(Long invoiceId, String ownerEmail) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found with id " + invoiceId));

        if (ownerEmail != null
                && !invoice.getOrder().getCreatedBy().getEmail().equalsIgnoreCase(ownerEmail)) {
            throw new ResourceNotFoundException("Invoice not found with id " + invoiceId);
        }

        return paymentRepository.findByInvoiceIdOrderByPaymentDateDescIdDesc(invoiceId).stream()
                .map(paymentMapper::toResponse)
                .toList();
    }

    private BigDecimal paidAmount(Long invoiceId) {
        BigDecimal sum = paymentRepository.sumAmountByInvoiceId(invoiceId);
        return sum == null ? BigDecimal.ZERO : sum;
    }
}