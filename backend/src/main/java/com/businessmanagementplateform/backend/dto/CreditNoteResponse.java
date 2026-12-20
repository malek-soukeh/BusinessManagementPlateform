package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CreditNoteResponse(
        Long id,
        String creditNoteNumber,
        Long invoiceId,
        LocalDate issueDate,
        String reason,
        boolean restocked,
        BigDecimal totalAmount,
        @Schema(description = "Somme rendue au client : la part de l'avoir déjà payée.")
        BigDecimal refundAmount,
        String refundMethod,
        String createdBy,
        List<Item> items
) {

    public record Item(String productReference, String productName, Integer quantity, BigDecimal subtotal) {
    }
}
