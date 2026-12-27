package com.businessmanagementplateform.backend.dto;

import com.businessmanagementplateform.backend.enums.PaymentMethod;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /api/deliveries/{id}/complete. */
public record CompleteDeliveryRequest(
        @NotBlank @Size(max = 150)
        @Schema(description = "Nom de la personne qui a reçu la marchandise.", example = "Sami Trabelsi")
        String recipientName,

        @Schema(description = "Mode de paiement du client à la livraison, pour la totalité ; espèces par défaut.", example = "CASH", nullable = true)
        PaymentMethod paymentMethod
)  {

    public CompleteDeliveryRequest(String recipientName) {
        this(recipientName, null);
    }

    /** How the customer paid, in full; cash when not given. */
    public PaymentMethod paidWith() {
        return paymentMethod == null ? PaymentMethod.CASH : paymentMethod;
    }
}
