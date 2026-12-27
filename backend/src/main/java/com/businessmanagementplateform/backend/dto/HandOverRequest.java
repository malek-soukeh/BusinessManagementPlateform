package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Body of POST /api/couriers/{id}/handovers. */
public record HandOverRequest(
        @NotNull @Digits(integer = 11, fraction = 3)
        @Schema(description = "Espèces attendues, telles qu'affichées : refusé si elles ont changé entre-temps.")
        BigDecimal expectedCash,

        @NotNull @DecimalMin("0") @Digits(integer = 11, fraction = 3)
        @Schema(description = "Espèces comptées par le responsable.")
        BigDecimal receivedCash,

        @Size(max = 500)
        @Schema(description = "Obligatoire quand les espèces comptées diffèrent des espèces attendues.")
        String note
) {
}
