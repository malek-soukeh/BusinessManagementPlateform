package com.businessmanagementplateform.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** A courier gives a manager the cash and cheques collected since his last handover (V24). */
@Entity
@Table(name = "cash_handovers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CashHandover extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "courier_id", nullable = false)
    private User courier;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "received_by", nullable = false)
    private User receivedBy;

    @Column(name = "handed_at", nullable = false)
    private Instant handedAt;

    /** Cash collected less cash given back for returns. */
    @Column(name = "expected_cash", nullable = false, precision = 14, scale = 3)
    private BigDecimal expectedCash;

    /** What the manager counted. */
    @Column(name = "received_cash", nullable = false, precision = 14, scale = 3)
    private BigDecimal receivedCash;

    @Column(name = "check_count", nullable = false)
    private Integer checkCount;

    @Column(name = "check_amount", nullable = false, precision = 14, scale = 3)
    private BigDecimal checkAmount;

    /** Why the cash counted differs, when it does. */
    @Column(length = 500)
    private String note;

    public BigDecimal getDifference() {
        return receivedCash.subtract(expectedCash);
    }
}
