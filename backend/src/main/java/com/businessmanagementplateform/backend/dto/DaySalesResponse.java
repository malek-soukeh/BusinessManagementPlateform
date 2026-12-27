package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** The sales at the counter of a day (D54): his own for a cashier, by cashier for the management. */
public record DaySalesResponse(
        LocalDate date,
        @Schema(description = "Ventes non annulées.") int salesCount,
        int cancelledCount,
        @Schema(description = "Total TTC des ventes non annulées : les espèces qui doivent être en caisse.")
        BigDecimal totalAmount,
        List<CashierDay> cashiers
) {
    public record CashierDay(Long cashierId, String cashierName, int salesCount, int cancelledCount,
                             BigDecimal totalAmount) {
    }
}
