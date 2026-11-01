package com.businessmanagementplateform.backend.dto;

import java.math.BigDecimal;

/** Quantity sold of a product and its amount before tax (sum of the order lines). */
public record ProductSalesResponse(
        Long productId,
        String reference,
        String name,
        Long quantitySold,
        BigDecimal amountHt
) {
}
