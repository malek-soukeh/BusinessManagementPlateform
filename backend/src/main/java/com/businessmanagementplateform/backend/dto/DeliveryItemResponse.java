package com.businessmanagementplateform.backend.dto;

/** What the courier carries: no price. The line id is the one to give for a partial refusal. */
public record DeliveryItemResponse(Long orderItemId, String productReference, String productName, Integer quantity) {
}
