package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** What the cash screen needs to show the total with tax and to print the receipt. */
public record SaleSettingsResponse(
        BigDecimal taxRate,
        BigDecimal stampDuty,
        @Schema(description = "Remise la plus forte que l'utilisateur connecté peut faire, en %.")
        BigDecimal maxDiscountRate,
        String companyName,
        String companyAddress,
        String companyPhone,
        String companyTaxNumber
) {
}
