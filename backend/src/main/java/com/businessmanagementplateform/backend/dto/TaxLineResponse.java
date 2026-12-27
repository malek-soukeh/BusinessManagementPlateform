package com.businessmanagementplateform.backend.dto;

import com.businessmanagementplateform.backend.entity.TaxLine;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

/** The VAT of a document at one rate. */
public record TaxLineResponse(
        @Schema(example = "19.00") BigDecimal rate,
        @Schema(description = "Montant HT à ce taux, après sa part de la remise.", example = "95.000") BigDecimal taxable,
        @Schema(example = "18.050") BigDecimal taxAmount
) {

    public static List<TaxLineResponse> of(List<TaxLine> lines) {
        return lines.stream().map(line -> new TaxLineResponse(line.getRate(), line.getTaxable(), line.getTaxAmount())).toList();
    }
}
