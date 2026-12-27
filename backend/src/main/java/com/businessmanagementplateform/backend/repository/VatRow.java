package com.businessmanagementplateform.backend.repository;

import java.math.BigDecimal;

/** The VAT of documents at one rate, summed over a period. */
public interface VatRow {

    BigDecimal getRate();

    BigDecimal getTaxable();

    BigDecimal getTaxAmount();
}
