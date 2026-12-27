package com.businessmanagementplateform.backend.dto;

import java.math.BigDecimal;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** A delivery. Its only amount is the one the courier collects: he never sees the prices of the lines. */
public record DeliveryResponse(
        Long id,
        Long orderId,
        String orderNumber,
        @Schema(description = "Statut de la commande : CONFIRMED (à livrer), SHIPPED (en route), DELIVERED (livrée).")
        String status,
        String customerName,
        String customerCompany,
        String address,
        String phone,
        LocalDate plannedDate,
        String note,
        Long courierId,
        String courierName,
        Instant startedAt,
        Instant deliveredAt,
        String recipientName,
        Integer failedAttempts,
        @Schema(description = "Dernier échec, effacé dès que la livraison est replanifiée ou repartie.", nullable = true)
        Instant failedAt,
        @Schema(description = "CUSTOMER_ABSENT, REFUSED, WRONG_ADDRESS ou OTHER.", nullable = true)
        String failureReason,
        String failureNote,
        @Schema(description = "Annulation automatique de la commande sans nouvelle livraison planifiée.", nullable = true)
        Instant autoCancelAt,
        @Schema(description = "Montant TTC à encaisser à la livraison ; null quand aucune facture ne se fera seule.", nullable = true)
        BigDecimal amountDue,
        List<DeliveryItemResponse> items
) {
}
