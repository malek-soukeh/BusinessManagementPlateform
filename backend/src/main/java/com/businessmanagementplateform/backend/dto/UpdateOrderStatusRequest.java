package com.businessmanagementplateform.backend.dto;

import com.businessmanagementplateform.backend.enums.PaymentMethod;
import io.swagger.v3.oas.annotations.media.Schema;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateOrderStatusRequest(
        @NotNull
        OrderStatus status,

        @Schema(description = "Pour DELIVERED : mode de paiement du client à la livraison ; espèces par défaut.", nullable = true)
        PaymentMethod paymentMethod
)  {

    public UpdateOrderStatusRequest(OrderStatus status) {
        this(status, null);
    }

    /** How the customer paid, in full; cash when not given. */
    public PaymentMethod paidWith() {
        return paymentMethod == null ? PaymentMethod.CASH : paymentMethod;
    }
}