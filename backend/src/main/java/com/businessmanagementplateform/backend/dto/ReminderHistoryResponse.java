package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** The reminders of an invoice, and what can be done next. */
public record ReminderHistoryResponse(
        @Schema(description = "Un serveur d'e-mail est configuré : les relances peuvent partir.")
        boolean emailEnabled,
        @Schema(description = "La facture peut être relancée (émise ou en retard, avec un reste à payer).")
        boolean remindable,
        @Schema(description = "Niveau de la prochaine relance (1 à 3).", example = "2")
        int nextLevel,
        @Schema(description = "Adresse de destination : l'e-mail du client.")
        String recipient,
        List<ReminderResponse> reminders
) {
}
