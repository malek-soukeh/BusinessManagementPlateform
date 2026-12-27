package com.businessmanagementplateform.backend.dto;

import com.businessmanagementplateform.backend.enums.PaymentMethod;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** A part of the payment of a sale: the parts add up to its total. */
public record SaleTenderRequest(
        @NotNull
        @Schema(description = "CASH, CARD ou CHECK.")
        PaymentMethod method,

        @NotNull @DecimalMin("0.0") @Digits(integer = 11, fraction = 3)
        BigDecimal amount,

        @DecimalMin("0.0") @Digits(integer = 11, fraction = 3)
        @Schema(description = "Espèces remises par le client pour cette part ; vide : le compte exact.", nullable = true)
        BigDecimal cashReceived
) {
}
