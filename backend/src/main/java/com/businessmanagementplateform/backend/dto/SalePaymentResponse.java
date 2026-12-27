package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/** A part of the payment of a sale. */
public record SalePaymentResponse(
        String method,
        BigDecimal amount,
        @Schema(nullable = true)
        BigDecimal cashReceived,
        @Schema(description = "Monnaie rendue sur cette part.", nullable = true)
        BigDecimal changeDue
) {
}
