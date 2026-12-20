package com.businessmanagementplateform.backend.dto;

import com.businessmanagementplateform.backend.enums.PaymentMethod;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Body of POST /api/invoices/{id}/credit-notes: what the customer gives back. */
public record CreateCreditNoteRequest(
        @NotBlank @Size(max = 255) String reason,
        @Schema(description = "true : la marchandise retourne en stock ; false : abîmée, perdue ou jamais reçue.")
        @NotNull Boolean restock,
        @Schema(description = "Obligatoire seulement si de l'argent doit être rendu.", nullable = true)
        PaymentMethod refundMethod,
        @NotEmpty @Size(max = 200) List<@NotNull @Valid Item> items
) {

    public record Item(@NotNull Long orderItemId, @NotNull @Min(1) Integer quantity) {
    }
}
