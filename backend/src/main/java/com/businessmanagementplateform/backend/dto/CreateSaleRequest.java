package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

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
        List<@Valid SaleItemRequest> items,

        @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2)
        @Schema(description = "Remise en % sur tout le ticket (HT) ; vide : aucune.", nullable = true)
        BigDecimal discountRate,

        @NotEmpty @Size(max = 3)
        @Schema(description = "Paiement, éventuellement en plusieurs modes ; la somme est le total TTC.")
        List<@Valid SaleTenderRequest> tenders,

        @NotNull @DecimalMin("0.0") @Digits(integer = 11, fraction = 3)
        @Schema(description = "Total TTC affiché au client : la vente est refusée s'il diffère de celui du serveur.")
        BigDecimal expectedTotal
) {
}
