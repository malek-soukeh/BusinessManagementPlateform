package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

public record OrderItemResponse(
        Long id,
        Long productId,
        String productReference,
        String productName,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal subtotal,
        Integer returnedQuantity,
        @Schema(description = "Taux de TVA de la ligne en %.", example = "19.00")
        BigDecimal taxRate
) {
}