package com.businessmanagementplateform.backend.entity;

import java.time.Instant;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "invoices")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Invoice extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "invoice_number", nullable = false, unique = true, length = 30)
    private String invoiceNumber;

    // Several invoices per order: the cancelled ones are kept, a single one stays active (partial unique index, V10).
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal subtotal;

    @Column(name = "tax_amount", nullable = false, precision = 14, scale = 3)
    private BigDecimal taxAmount;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal discount;

    /** VAT rate in percent the invoice was issued with (V13). */
    /** The rate when all the lines have the same one; null when the invoice has several (see the taxes). */
    @Column(name = "tax_rate", precision = 5, scale = 2)
    private BigDecimal taxRate;

    /** VAT by rate, from the highest (D50); their sum is the tax amount. */
    @ElementCollection
    @CollectionTable(name = "invoice_taxes", joinColumns = @JoinColumn(name = "invoice_id"))
    @OrderBy("rate DESC")
    @Builder.Default
    private List<TaxLine> taxes = new ArrayList<>();

    /** Stamp duty (timbre fiscal) included in the total (V13); 0 on the invoices issued before. */
    @Column(name = "stamp_duty", nullable = false, precision = 14, scale = 3)
    @Builder.Default
    private BigDecimal stampDuty = BigDecimal.ZERO.setScale(3);

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 3)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private InvoiceStatus status = InvoiceStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 20)
    @Builder.Default
    private PaymentStatus paymentStatus = PaymentStatus.UNPAID;

    /** Sum of the credit notes, tax included (V22): the invoice itself is never changed. */
    @Column(name = "credited_amount", nullable = false, precision = 14, scale = 3)
    @Builder.Default
    private BigDecimal creditedAmount = BigDecimal.ZERO.setScale(3);

    /** What was given back to the customer with the credit notes (V22). */
    @Column(name = "refunded_amount", nullable = false, precision = 14, scale = 3)
    @Builder.Default
    private BigDecimal refundedAmount = BigDecimal.ZERO.setScale(3);

    /** When the invoice was e-mailed to the customer, at the delivery (V23). */
    @Column(name = "emailed_at")
    private Instant emailedAt;

    /** What the customer really owes for this invoice, before his payments. */
    public BigDecimal getNetTotal() {
        return totalAmount.subtract(creditedAmount);
    }

    /** Statuses after a correction of the payments or a credit note. Not for a cancelled invoice. */
    public void refreshPaymentState(BigDecimal paid, LocalDate today) {
        if (getNetTotal().compareTo(paid) <= 0) {
            paymentStatus = PaymentStatus.PAID;
            status = InvoiceStatus.PAID;
            return;
        }
        paymentStatus = paid.signum() > 0 ? PaymentStatus.PARTIALLY_PAID : PaymentStatus.UNPAID;
        status = InvoiceStatus.ISSUED;
    }
}
