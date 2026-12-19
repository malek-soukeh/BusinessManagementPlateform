package com.businessmanagementplateform.backend.dto;

import java.math.BigDecimal;

/** What the cash screen needs to show the total with tax and to print the receipt. */
public record SaleSettingsResponse(
        BigDecimal taxRate,
        BigDecimal stampDuty,
        String companyName,
        String companyAddress,
        String companyPhone,
        String companyTaxNumber
) {
}
