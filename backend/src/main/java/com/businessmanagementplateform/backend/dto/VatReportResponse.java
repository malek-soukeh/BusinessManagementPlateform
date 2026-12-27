package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** VAT collected over a period, by rate: what the invoices charged less what the credit notes gave back. */
public record VatReportResponse(
        LocalDate from,
        LocalDate to,
        List<Rate> rates,
        @Schema(description = "Somme des montants HT nets.") BigDecimal taxable,
        @Schema(description = "TVA collectée nette, à déclarer.") BigDecimal taxAmount
) {

    public record Rate(
            BigDecimal rate,
            BigDecimal invoicedTaxable,
            BigDecimal invoicedTax,
            BigDecimal creditedTaxable,
            BigDecimal creditedTax,
            @Schema(description = "HT facturé moins HT des avoirs.") BigDecimal taxable,
            @Schema(description = "TVA facturée moins TVA des avoirs.") BigDecimal taxAmount
    ) {
    }
}
