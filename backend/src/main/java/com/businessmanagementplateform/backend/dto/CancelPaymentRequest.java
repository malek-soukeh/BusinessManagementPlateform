package com.businessmanagementplateform.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /api/invoices/{id}/payments/{paymentId}/cancel. */
public record CancelPaymentRequest(@NotBlank @Size(max = 255) String reason) {
}
