package com.businessmanagementplateform.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;

/** The VAT of a document at one rate: its net amount excluding tax and the VAT on it. */
@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
@ToString
public class TaxLine {

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal rate;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal taxable;

    @Column(name = "tax_amount", nullable = false, precision = 14, scale = 3)
    private BigDecimal taxAmount;
}
