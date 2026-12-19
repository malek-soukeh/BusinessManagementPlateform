package com.businessmanagementplateform.backend.dto;

/** What the courier carries: no price. */
public record DeliveryItemResponse(String productReference, String productName, Integer quantity) {
}
