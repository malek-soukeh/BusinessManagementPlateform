package com.businessmanagementplateform.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PurchaseOrderSummaryResponse(
        Long id,
        String orderNumber,
        Long supplierId,
        String supplierName,
        LocalDate orderDate,
        LocalDate expectedDate,
        String status,
        BigDecimal totalAmount,
        int itemCount
) {
}
