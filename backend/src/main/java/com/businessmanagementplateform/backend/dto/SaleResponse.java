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
        List<OrderItemResponse> items,
        BigDecimal subtotal,
        BigDecimal taxRate,
        BigDecimal taxAmount,
        BigDecimal stampDuty,
        BigDecimal totalAmount,
        @Schema(description = "Mode de paiement ; vide si le total est nul.", nullable = true)
        String method,
        @Schema(nullable = true)
        BigDecimal cashReceived,
        @Schema(description = "Monnaie rendue.", nullable = true)
        BigDecimal changeDue,
        @Schema(description = "Vente annulée : stock rendu et client remboursé.")
        boolean cancelled,
        @Schema(nullable = true)
        Instant cancelledAt,
        @Schema(nullable = true)
        String cancelReason
) {
}
