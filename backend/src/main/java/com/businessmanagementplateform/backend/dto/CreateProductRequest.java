package com.businessmanagementplateform.backend.dto;

import jakarta.validation.constraints.Pattern;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateProductRequest(
        @NotBlank @Size(max = 50)
        String reference,

        @NotBlank @Size(max = 200)
        String name,

        @Size(max = 2000)
        String description,

        @NotNull @DecimalMin(value = "0.0", inclusive = false) @Digits(integer = 11, fraction = 3)
        BigDecimal purchasePrice,

        @NotNull @DecimalMin(value = "0.0", inclusive = false) @Digits(integer = 11, fraction = 3)
        BigDecimal sellingPrice,

        @NotNull @Min(0)
        Integer quantity,

        @Min(0)
        Integer minimumStock,

        @NotNull
        Long categoryId,

        @Size(max = 50) @Pattern(regexp = "^[0-9A-Za-z\\-.]*$")
        @Schema(description = "Code-barres (EAN-13, UPC…), unique ; facultatif.", example = "6191234567890", nullable = true)
        String barcode,
        @DecimalMin("0.0") @DecimalMax("100.0") @Digits(integer = 3, fraction = 2)
        @Schema(description = "Taux de TVA en % ; celui par défaut (INVOICE_TAX_RATE) à la création s'il est absent, "
                + "inchangé à la modification.", example = "19", nullable = true)
        BigDecimal taxRate
) {

    public CreateProductRequest(String reference, String name, String description, BigDecimal purchasePrice,
            BigDecimal sellingPrice, Integer quantity, Integer minimumStock, Long categoryId) {
        this(reference, name, description, purchasePrice,
                sellingPrice, quantity, minimumStock, categoryId, null, null);
    }
}