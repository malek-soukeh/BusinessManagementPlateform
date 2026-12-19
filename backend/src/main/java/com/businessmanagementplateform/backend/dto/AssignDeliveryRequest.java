package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Body of PUT /api/orders/{id}/delivery. */
public record AssignDeliveryRequest(
        @NotNull
        Long courierId,
        @Size(max = 255)
        @Schema(description = "Adresse de livraison ; vide : celle du client.", example = "12 rue de Marseille, Tunis")
        String address,
        @Size(max = 20)
        @Schema(description = "Téléphone à appeler ; vide : celui du client.")
        String phone,
        LocalDate plannedDate,
        @Size(max = 500)
        @Schema(description = "Consignes pour le livreur.", example = "Appeler avant de passer.")
        String note
) {
}
