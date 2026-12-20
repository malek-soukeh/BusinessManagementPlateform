package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** A delivery, without any amount: a courier never sees the prices. */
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
        List<DeliveryItemResponse> items
) {
}
