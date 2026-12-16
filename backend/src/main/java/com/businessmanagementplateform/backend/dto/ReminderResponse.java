package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** One payment reminder of an invoice. */
public record ReminderResponse(
        Long id,
        @Schema(description = "1 : rappel courtois, 2 : relance, 3 : dernier rappel.", example = "1")
        int level,
        String recipient,
        @Schema(description = "SENT ou FAILED.")
        String status,
        @Schema(description = "Raison de l'échec de l'envoi.")
        String error,
        boolean automatic,
        @Schema(description = "Utilisateur qui l'a envoyée ; vide pour l'envoi automatique.")
        String sentBy,
        Instant sentAt
) {
}
