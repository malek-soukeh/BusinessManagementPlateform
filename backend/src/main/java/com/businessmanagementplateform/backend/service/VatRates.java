package com.businessmanagementplateform.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** The VAT rate a new product gets unless another one is chosen (INVOICE_TAX_RATE). */
@Component
public class VatRates {

    private final BigDecimal defaultRate;

    public VatRates(@Value("${app.invoice.tax-rate:19}") BigDecimal defaultRate) {
        this.defaultRate = defaultRate.setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal defaultRate() {
        return defaultRate;
    }
}
