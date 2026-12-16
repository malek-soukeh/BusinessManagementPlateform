package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** Body of POST /api/quotes and PUT /api/quotes/{id}. */
public record CreateQuoteRequest(
        @NotNull
        Long customerId,
        @Schema(description = "Date de fin de validité (yyyy-MM-dd) ; par défaut, aujourd'hui + 30 jours.",
                example = "2026-12-31")
        LocalDate validUntil,
        @Size(max = 1000)
        @Schema(description = "Conditions ou remarques imprimées sur le devis.", example = "Livraison sous 10 jours.")
        String notes,
        @NotEmpty
        List<@Valid OrderItemRequest> items
) {
}
