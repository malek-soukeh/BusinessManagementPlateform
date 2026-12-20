package com.businessmanagementplateform.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /api/sales/{id}/cancel. */
public record CancelSaleRequest(@NotBlank @Size(max = 255) String reason) {
}
