package com.businessmanagementplateform.backend.dto;

import java.math.BigDecimal;

/** Sales of a customer over a period (totals of the issued invoices, taxes included). */
public record CustomerSalesResponse(
        Long customerId,
        String customerName,
        String company,
        Long invoiceCount,
        BigDecimal total
) {
}
