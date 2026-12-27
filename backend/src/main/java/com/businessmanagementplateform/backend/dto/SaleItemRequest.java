package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** A line of a sale at the counter. */
public record SaleItemRequest(
        @NotNull
        Long productId,

        @NotNull @Min(1) @Max(100000)
        Integer quantity,

        @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2)
        @Schema(description = "Remise en % sur le prix de vente ; vide : aucune.", example = "10", nullable = true)
        BigDecimal discountRate
) {

    public SaleItemRequest(Long productId, Integer quantity) {
        this(productId, quantity, null);
    }
}
