package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** What a courier holds: the cash and cheques collected, less the cash given back, since his last handover. */
public record CourierCashResponse(
        Long courierId,
        String courierName,
        @Schema(description = "Espèces à remettre : encaissées moins rendues ; négatif quand le livreur a avancé de l'argent.")
        BigDecimal cashAmount,
        Integer checkCount,
        BigDecimal checkAmount,
        List<Item> items
) {

    /**
     * A payment collected, or a refund given (negative amount).
     *
     * @param kind PAYMENT or REFUND
     */
    public record Item(String kind, Long id, Instant date, String orderNumber, String invoiceNumber,
                       String customerName, String method, BigDecimal amount) {
    }
}
