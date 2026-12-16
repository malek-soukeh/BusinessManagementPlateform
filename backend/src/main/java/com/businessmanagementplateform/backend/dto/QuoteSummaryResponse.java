package com.businessmanagementplateform.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Item of GET /api/quotes. */
public record QuoteSummaryResponse(
        Long id,
        String quoteNumber,
        Long customerId,
        String customerName,
        LocalDate issueDate,
        LocalDate validUntil,
        String status,
        BigDecimal totalAmount,
        BigDecimal totalWithTax,
        Long orderId,
        String orderNumber,
        String createdBy
) {
}
