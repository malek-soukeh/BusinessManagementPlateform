package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.entity.TaxLine;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class VatTest {

    private static Vat.Base base(String rate, String amount) {
        return new Vat.Base(new BigDecimal(rate), new BigDecimal(amount));
    }

    private static TaxLine line(String rate, String taxable, String tax) {
        return new TaxLine(new BigDecimal(rate).setScale(2), new BigDecimal(taxable), new BigDecimal(tax));
    }

    @Test
    void addsTheLinesUpByRate_fromTheHighest() {
        Vat.Breakdown vat = Vat.of(List.of(base("7", "10.000"), base("19", "100.000"), base("19", "50.000")), null);

        assertThat(vat.lines()).containsExactly(line("19", "150.000", "28.500"), line("7", "10.000", "0.700"));
        assertThat(vat.taxable()).isEqualByComparingTo("160.000");
        assertThat(vat.tax()).isEqualByComparingTo("29.200");
        assertThat(vat.singleRate()).isNull();
    }

    @Test
    void sharesTheDiscountInProportion_theLastRateTakingTheRounding() {
        // 10.000 off 300.000: 6.667 on the 19 %, the rest (3.333) on the 7 %.
        Vat.Breakdown vat = Vat.of(List.of(base("19", "200.000"), base("7", "100.000")), new BigDecimal("10.000"));

        assertThat(vat.lines()).containsExactly(line("19", "193.333", "36.733"), line("7", "96.667", "6.767"));
        assertThat(vat.taxable()).isEqualByComparingTo("290.000");
    }

    @Test
    void oneRate_givesTheSameAsBefore() {
        Vat.Breakdown vat = Vat.of(List.of(base("19", "100.000")), new BigDecimal("5.000"));

        assertThat(vat.lines()).containsExactly(line("19", "95.000", "18.050"));
        assertThat(vat.singleRate()).isEqualByComparingTo("19");
    }

    @Test
    void anExemptLine_hasNoVat() {
        assertThat(Vat.of(List.of(base("0", "12.500")), null).tax()).isEqualByComparingTo("0");
    }
}
