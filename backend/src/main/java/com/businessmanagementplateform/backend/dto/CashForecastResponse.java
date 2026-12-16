package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Cash forecast: when the unpaid invoices should be collected. The expected date of an invoice is its
 * due date plus the usual delay of its customer (average of his past payments).
 */
public record CashForecastResponse(
        LocalDate today,
        @Schema(description = "Dernier jour de la période prévue (dimanche de la dernière semaine).")
        LocalDate horizonEnd,
        int weeks,
        @Schema(description = "Déjà en retard sur la date prévue : encaissement incertain.")
        BigDecimal overdueAmount,
        int overdueCount,
        @Schema(description = "Attendu d'ici dimanche.")
        BigDecimal thisWeekAmount,
        @Schema(description = "Attendu dans les 30 prochains jours.")
        BigDecimal next30DaysAmount,
        @Schema(description = "Attendu sur toute la période (hors retards).")
        BigDecimal horizonAmount,
        @Schema(description = "Attendu après la période.")
        BigDecimal laterAmount,
        @Schema(description = "Déjà encaissé depuis le 1er du mois.")
        BigDecimal collectedThisMonth,
        List<Week> weekly,
        List<ExpectedPayment> payments
) {

    /** One week of the forecast, Monday to Sunday. */
    public record Week(LocalDate start, LocalDate end, BigDecimal amount, int count) {
    }

    /** What an invoice should bring, and when. */
    public record ExpectedPayment(
            Long invoiceId,
            String invoiceNumber,
            Long customerId,
            String customerName,
            BigDecimal remaining,
            LocalDate dueDate,
            LocalDate expectedDate,
            @Schema(description = "Retard habituel du client, en jours, ajouté à l'échéance.")
            int customerDelayDays,
            @Schema(description = "La date prévue est déjà passée.")
            boolean overdue
    ) {
    }
}
