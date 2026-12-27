package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** A sale at the counter, with everything its receipt shows. */
public record SaleResponse(
        @Schema(description = "Identifiant de la commande.")
        Long id,
        String orderNumber,
        Long invoiceId,
        String invoiceNumber,
        Instant soldAt,
        String cashierName,
        String customerName,
        @Schema(description = "Vrai pour une vente sans nom (client comptoir).")
        boolean walkIn,
        List<SaleItemResponse> items,
        BigDecimal subtotal,
        @Schema(description = "Remise HT sur tout le ticket.")
        BigDecimal discount,
        @Schema(description = "Taux de TVA quand toutes les lignes ont le même ; null sinon.", nullable = true)
        BigDecimal taxRate,
        @Schema(description = "TVA par taux, du plus fort au plus faible.")
        List<TaxLineResponse> taxes,
        BigDecimal taxAmount,
        BigDecimal stampDuty,
        BigDecimal totalAmount,
        @Schema(description = "Les modes de paiement ; vide si le total est nul.")
        List<SalePaymentResponse> payments,
        @Schema(description = "Monnaie rendue en tout.", nullable = true)
        BigDecimal changeDue,
        @Schema(description = "Vente annulée : stock rendu et client remboursé.")
        boolean cancelled,
        @Schema(nullable = true)
        Instant cancelledAt,
        @Schema(nullable = true)
        String cancelReason,
        @Schema(description = "Le responsable qui a accepté l'annulation.", nullable = true)
        String cancelApprovedBy
) {
}
