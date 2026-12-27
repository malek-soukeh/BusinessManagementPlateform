package com.businessmanagementplateform.backend.entity;

import com.businessmanagementplateform.backend.enums.PaymentMethod;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethod method;

    /** Cash handed over by the customer at the counter, for the change on the receipt (V18). */
    @Column(name = "cash_received", precision = 14, scale = 3)
    private BigDecimal cashReceived;

    @Column(name = "payment_date", nullable = false)
    private Instant paymentDate;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    /** Given back to the customer: the payment is kept but no longer counts as received (V20). */
    @Column(name = "refunded_at")
    private Instant refundedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refunded_by")
    private User refundedBy;

    @Column(name = "refund_reason", length = 255)
    private String refundReason;

    /** The handover of the courier that gave this money in or out; null until then (V24). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "handover_id")
    private CashHandover handover;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}