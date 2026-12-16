package com.businessmanagementplateform.backend.entity;

import com.businessmanagementplateform.backend.enums.ReminderStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/** One attempt to remind a customer of an unpaid invoice (V15). */
@Entity
@Table(name = "payment_reminders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentReminder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    /** 1: polite reminder, 2: firmer reminder, 3: last reminder. SMALLINT in the database (V15). */
    @Column(nullable = false)
    @JdbcTypeCode(SqlTypes.SMALLINT)
    private Integer level;

    @Column(nullable = false)
    private String recipient;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReminderStatus status;

    /** Why the e-mail could not be sent. */
    @Column(length = 500)
    private String error;

    @Column(nullable = false)
    private boolean automatic;

    /** E-mail of the user who sent it; null for the daily job. */
    @Column(name = "sent_by")
    private String sentBy;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;
}
