package com.businessmanagementplateform.backend.dto;

import com.businessmanagementplateform.backend.enums.PaymentMethod;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreateInvoiceRequest(
        @NotNull
        Long orderId,

        @DecimalMin("0.0") @Digits(integer = 11, fraction = 3)
        BigDecimal discount,

        @Schema(description = "Mode de paiement : la facture est réglée en totalité dès sa création ; espèces par défaut.",
                example = "CASH", nullable = true)
        PaymentMethod paymentMethod
) {
}