package com.businessmanagementplateform.backend.dto;

import java.math.BigDecimal;

/** A line of the receipt; the unit price is the one charged, after the discount. */
public record SaleItemResponse(
        Long productId,
        String productReference,
        String productName,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal discountRate,
        BigDecimal subtotal,
        BigDecimal taxRate
) {
}
