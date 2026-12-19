package com.businessmanagementplateform.backend.dto;

import com.businessmanagementplateform.backend.enums.PaymentMethod;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Body of POST /api/sales. */
public record CreateSaleRequest(
        @NotNull
        @Schema(description = "Identifiant choisi par l'écran pour cette vente : renvoyée, elle n'est enregistrée qu'une fois.")
        UUID requestId,
        @Schema(description = "Client ; vide : client comptoir.")
        Long customerId,
        @NotEmpty
        List<@Valid OrderItemRequest> items,
        @NotNull
        @Schema(description = "CASH, CARD ou CHECK.")
        PaymentMethod method,
        @NotNull @DecimalMin("0.0") @Digits(integer = 11, fraction = 3)
        @Schema(description = "Total TTC affiché au client : la vente est refusée s'il diffère de celui du serveur.")
        BigDecimal expectedTotal,
        @DecimalMin("0.0") @Digits(integer = 11, fraction = 3)
        @Schema(description = "Espèces remises par le client ; vide : le compte exact.")
        BigDecimal cashReceived
) {
}
