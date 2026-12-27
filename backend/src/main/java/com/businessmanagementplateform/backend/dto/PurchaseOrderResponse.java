package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record PurchaseOrderResponse(
        Long id,
        String orderNumber,
        Long supplierId,
        String supplierName,
        LocalDate orderDate,
        LocalDate expectedDate,
        String status,
        @Schema(description = "Total HT aux coûts convenus.") BigDecimal totalAmount,
        String notes,
        String createdBy,
        List<Item> items,
        @Schema(description = "Réceptions, les plus anciennes d'abord.") List<Reception> receptions,
        Instant createdAt,
        Instant updatedAt
) {

    public record Item(Long id, Long productId, String productReference, String productName, Integer quantity,
                       BigDecimal unitCost, BigDecimal subtotal, Integer receivedQuantity) {
    }

    public record Reception(Instant receivedAt, String productReference, String productName, Integer quantity,
                            String receivedBy, String note) {
    }
}
