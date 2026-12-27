package com.businessmanagementplateform.backend.entity;

import com.businessmanagementplateform.backend.enums.PaymentMethod;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Corrects an issued invoice after a return (V22). Never modified nor deleted. */
@Entity
@Table(name = "credit_notes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreditNote extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "credit_note_number", nullable = false, unique = true, length = 30)
    private String creditNoteNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    @Column(nullable = false, length = 255)
    private String reason;

    /** The goods went back to the stock. */
    @Column(nullable = false)
    private boolean restocked;

    /** Returned lines excluding tax, before their share of the discount. */
    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal discount;

    @Column(name = "tax_amount", nullable = false, precision = 14, scale = 3)
    private BigDecimal taxAmount;

    /** Only given back when the whole invoice is credited. */
    @Column(name = "stamp_duty", nullable = false, precision = 14, scale = 3)
    private BigDecimal stampDuty;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 3)
    private BigDecimal totalAmount;

    /** The part the customer had already paid, given back to him. */
    @Column(name = "refund_amount", nullable = false, precision = 14, scale = 3)
    private BigDecimal refundAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_method", length = 20)
    private PaymentMethod refundMethod;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    /** The handover of the courier that gave this money in or out; null until then (V24). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "handover_id")
    private CashHandover handover;

    @OneToMany(mappedBy = "creditNote", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    @Builder.Default
    private List<CreditNoteItem> items = new ArrayList<>();

    /** VAT given back, by rate, from the highest (D50). */
    @ElementCollection
    @CollectionTable(name = "credit_note_taxes", joinColumns = @JoinColumn(name = "credit_note_id"))
    @OrderBy("rate DESC")
    @Builder.Default
    private List<TaxLine> taxes = new ArrayList<>();

    public void addItem(CreditNoteItem item) {
        items.add(item);
        item.setCreditNote(this);
    }
}
