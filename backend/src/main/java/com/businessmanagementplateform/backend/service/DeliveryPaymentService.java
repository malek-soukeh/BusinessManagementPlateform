package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CreateInvoiceRequest;
import com.businessmanagementplateform.backend.dto.InvoiceResponse;
import com.businessmanagementplateform.backend.dto.CreatePaymentRequest;
import com.businessmanagementplateform.backend.dto.PaymentResponse;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.entity.Order;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.PaymentMethod;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import java.util.Set;

/**
 * The money of an order, always paid at once and in full: by the customer to the courier when he receives the
 * goods, or to a manager who invoices the order by hand. An order cancelled after a failed delivery gives back what
 * was paid in advance.
 */
@Service
@RequiredArgsConstructor
public class DeliveryPaymentService {

    private static final Set<InvoiceStatus> PAYABLE = Set.of(InvoiceStatus.ISSUED);

    private final InvoiceRepository invoiceRepository;
    private final InvoiceService invoiceService;
    private final PaymentService paymentService;

    /** The invoice of the order that is not cancelled, if any. */
    @Transactional(readOnly = true)
    public Optional<Invoice> activeInvoice(Long orderId) {
        return invoiceRepository.findFirstByOrderIdOrderByIdDesc(orderId)
                .filter(invoice -> invoice.getStatus() != InvoiceStatus.CANCELLED);
    }

    /**
     * What the courier collects: the total of the invoice made at the delivery (no discount, usual stamp duty),
     * or nothing when the order was invoiced and paid in advance.
     */
    @Transactional(readOnly = true)
    public BigDecimal amountDue(Order order) {
        Optional<Invoice> invoice = activeInvoice(order.getId());
        if (invoice.isPresent()) {
            return remaining(invoice.get());
        }
        return invoiceService.totals(order.getTotalAmount().setScale(3, RoundingMode.HALF_UP),
                invoiceService.stampDuty()).total();
    }

    /** Records the payment of all that is left on the invoice of the order. Nothing without invoice. */
    @Transactional
    public Optional<PaymentResponse> collect(Order order, PaymentMethod method, String userEmail) {
        return activeInvoice(order.getId())
                .filter(invoice -> PAYABLE.contains(invoice.getStatus()))
                .filter(invoice -> remaining(invoice).signum() > 0)
                .map(invoice -> paymentService.record(invoice.getId(),
                        new CreatePaymentRequest(remaining(invoice), method, null), userEmail));
    }

    /** An invoice made by hand before the delivery: the customer pays it at once, in full. */
    @Transactional
    public InvoiceResponse invoicePaid(CreateInvoiceRequest request, String userEmail) {
        InvoiceResponse invoice = invoiceService.generate(request);
        if (invoice.totalAmount().signum() > 0) {
            paymentService.record(invoice.id(), new CreatePaymentRequest(invoice.totalAmount(),
                    request.paymentMethod() == null ? PaymentMethod.CASH : request.paymentMethod(), null), userEmail);
        }
        return invoiceService.findById(invoice.id(), null);
    }

    /**
     * The order is cancelled: its payments are cancelled with the reason (the money goes back to the customer),
     * then its invoice. Nothing without invoice.
     */
    @Transactional
    public void cancelInvoice(Order order, String reason, String userEmail) {
        activeInvoice(order.getId()).ifPresent(invoice -> {
            paymentService.findByInvoice(invoice.getId(), null).stream()
                    .filter(payment -> payment.refundedAt() == null)
                    .forEach(payment -> paymentService.cancel(invoice.getId(), payment.id(), reason, userEmail));
            invoiceService.cancel(invoice.getId());
        });
    }

    private BigDecimal remaining(Invoice invoice) {
        return invoice.getNetTotal().subtract(invoiceService.paidAmount(invoice.getId()))
                .max(BigDecimal.ZERO).setScale(3, RoundingMode.HALF_UP);
    }
}
