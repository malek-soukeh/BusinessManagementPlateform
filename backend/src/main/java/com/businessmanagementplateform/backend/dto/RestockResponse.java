package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** The products to order from the suppliers, the most urgent first. */
public record RestockResponse(
        @Schema(description = "Jours de ventes observés pour calculer la vitesse de vente.")
        int periodDays,
        @Schema(description = "Délai de livraison du fournisseur, en jours.")
        int leadDays,
        @Schema(description = "Jours de ventes couverts par la commande suggérée.")
        int coverageDays,
        int criticalCount,
        int soonCount,
        @Schema(description = "Coût d'achat estimé de toutes les quantités suggérées.")
        BigDecimal totalEstimatedCost,
        List<Item> items
) {

    public record Item(
            Long productId,
            String reference,
            String name,
            String categoryName,
            int quantity,
            @Schema(description = "Unités promises aux commandes en attente, prises à la confirmation.")
            int pendingQuantity,
            @Schema(description = "Stock moins les commandes en attente.")
            int available,
            @Schema(description = "Commandé aux fournisseurs et pas encore reçu (bons envoyés ou reçus en partie).")
            int incomingQuantity,
            int minimumStock,
            @Schema(description = "Unités vendues sur la période (confirmations moins annulations).")
            long soldUnits,
            BigDecimal averageDailySales,
            @Schema(description = "Jours avant rupture ; vide si le produit ne se vend pas.")
            Integer daysLeft,
            LocalDate stockoutDate,
            @Schema(description = "CRITICAL ou SOON.")
            String urgency,
            int suggestedQuantity,
            BigDecimal purchasePrice,
            BigDecimal estimatedCost
    ) {
    }
}
