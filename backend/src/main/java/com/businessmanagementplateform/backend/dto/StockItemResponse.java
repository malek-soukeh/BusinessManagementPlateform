package com.businessmanagementplateform.backend.dto;

/** A product listed in the stock alerts. */
public record StockItemResponse(
        Long productId,
        String reference,
        String name,
        int quantity,
        int minimumStock
) {
}
