package com.businessmanagementplateform.backend.dto;

import java.util.List;

/** Active products out of stock (quantity 0) and products at or under their minimum stock. */
public record StockAlertResponse(
        List<StockItemResponse> outOfStock,
        List<StockItemResponse> lowStock
) {
}
