package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record QuoteResponse(
        Long id,
        String quoteNumber,
        Long customerId,
        String customerName,
        LocalDate issueDate,
        LocalDate validUntil,
        String status,
        @Schema(description = "Total hors taxes.", example = "4500.000")
        BigDecimal totalAmount,
        @Schema(description = "Taux de TVA en % quand toutes les lignes ont le même ; null sinon.", example = "19.00", nullable = true)
        BigDecimal taxRate,
        @Schema(description = "TVA par taux, du plus fort au plus faible.")
        List<TaxLineResponse> taxes,
        BigDecimal taxAmount,
        @Schema(description = "Total TTC, hors timbre fiscal (ajouté sur la facture).", example = "5355.000")
        BigDecimal totalWithTax,
        String notes,
        @Schema(description = "Commande issue du devis, quand il a été transformé.")
        Long orderId,
        String orderNumber,
        String createdBy,
        List<OrderItemResponse> items,
        Instant createdAt,
        Instant updatedAt
) {
}
