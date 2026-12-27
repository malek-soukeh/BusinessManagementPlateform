package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** One line of the « À faire » card of the dashboard (D55): only given when there is something to do. */
public record TodoItemResponse(
        @Schema(description = "LOW_STOCK, ORDERS_TO_CONFIRM, FAILED_DELIVERIES, LATE_PURCHASE_ORDERS, CASH_TO_COLLECT, "
                + "UNPAID_INVOICES ou EXPIRING_QUOTES.")
        String code,
        long count
) {
}
