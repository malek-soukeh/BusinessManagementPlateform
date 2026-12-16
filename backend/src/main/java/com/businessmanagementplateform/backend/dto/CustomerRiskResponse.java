package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/** Payment risk of a customer. The amounts are null for an EMPLOYEE (like on the dashboard). */
public record CustomerRiskResponse(
        Long customerId,
        @Schema(description = "NEW (aucune facture), GOOD (fiable), WATCH (à surveiller) ou RISKY (à risque).")
        String level,
        @Schema(description = "Score de 0 (le pire) à 100 (le meilleur) ; vide pour un nouveau client.", example = "82")
        Integer score,
        int openInvoices,
        BigDecimal outstanding,
        int overdueInvoices,
        BigDecimal overdueAmount,
        @Schema(description = "Plus long retard en cours, en jours.")
        int maxDaysLate,
        @Schema(description = "Factures déjà payées, dont l'historique compte dans le score.")
        int paidInvoices,
        @Schema(description = "Part des factures payées à temps, en % ; vide sans historique.")
        Integer onTimeRate,
        @Schema(description = "Retard moyen des paiements passés, en jours ; vide sans historique.")
        Integer averageDaysLate,
        BigDecimal creditLimit,
        @Schema(description = "Plafond moins encours ; négatif quand le plafond est dépassé.")
        BigDecimal availableCredit,
        boolean creditExceeded
) {
}
