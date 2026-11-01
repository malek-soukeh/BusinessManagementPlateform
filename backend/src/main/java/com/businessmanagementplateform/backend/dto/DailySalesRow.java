package com.businessmanagementplateform.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One row of the daily sales query, built by a JPQL constructor expression. */
public record DailySalesRow(LocalDate day, Long invoiceCount, BigDecimal total) {
}
