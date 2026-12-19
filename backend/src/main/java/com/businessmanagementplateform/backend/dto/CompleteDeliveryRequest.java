package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /api/deliveries/{id}/complete. */
public record CompleteDeliveryRequest(
        @NotBlank @Size(max = 150)
        @Schema(description = "Nom de la personne qui a reçu la marchandise.", example = "Sami Trabelsi")
        String recipientName
) {
}
