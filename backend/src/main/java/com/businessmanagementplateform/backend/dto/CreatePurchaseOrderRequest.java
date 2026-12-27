package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Body of POST and PUT /api/purchase-orders. */
public record CreatePurchaseOrderRequest(
        @NotNull Long supplierId,
        @Schema(description = "Date de livraison prévue par le fournisseur ; facultative.", nullable = true) LocalDate expectedDate,
        @Size(max = 1000) String notes,
        @NotEmpty @Size(max = 200) List<@Valid Item> items
) {

    public record Item(
            @NotNull Long productId,
            @NotNull @Min(1) @Max(1_000_000) Integer quantity,
            @NotNull @DecimalMin("0.0") @Digits(integer = 11, fraction = 3)
            @Schema(description = "Coût unitaire HT convenu avec le fournisseur.", example = "12.500") BigDecimal unitCost
    ) {
    }
}
