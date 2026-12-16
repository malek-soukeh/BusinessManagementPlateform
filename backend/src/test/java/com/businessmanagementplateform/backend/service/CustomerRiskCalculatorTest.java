package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.service.CustomerRiskCalculator.Level;
import com.businessmanagementplateform.backend.service.CustomerRiskCalculator.OpenInvoice;
import com.businessmanagementplateform.backend.service.CustomerRiskCalculator.PaidInvoice;
import com.businessmanagementplateform.backend.service.CustomerRiskCalculator.Risk;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CustomerRiskCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);

    private static OpenInvoice open(String remaining, int daysLate) {
        return new OpenInvoice(new BigDecimal(remaining), TODAY.minusDays(daysLate));
    }

    /** An invoice due on a date and paid so many days after it (negative: before). */
    private static PaidInvoice paid(int daysLate) {
        LocalDate due = TODAY.minusDays(100);
        return new PaidInvoice(due, due.plusDays(daysLate));
    }

    @Test
    void aCustomerWithoutAnyInvoiceIsNew() {
        Risk risk = CustomerRiskCalculator.compute(List.of(), List.of(), null, TODAY);

        assertThat(risk.level()).isEqualTo(Level.NEW);
        assertThat(risk.score()).isNull();
        assertThat(risk.onTimeRate()).isNull();
        assertThat(risk.outstanding()).isEqualByComparingTo("0");
    }

    @Test
    void aCustomerWhoAlwaysPaysOnTimeScores100() {
        Risk risk = CustomerRiskCalculator.compute(List.of(open("500", -10)), List.of(paid(0), paid(-3)), null, TODAY);

        assertThat(risk.score()).isEqualTo(100);
        assertThat(risk.level()).isEqualTo(Level.GOOD);
        assertThat(risk.onTimeRate()).isEqualTo(100);
        assertThat(risk.averageDaysLate()).isZero();
        // An invoice not yet due is owed but not late.
        assertThat(risk.openInvoices()).isEqualTo(1);
        assertThat(risk.overdueInvoices()).isZero();
        assertThat(risk.outstanding()).isEqualByComparingTo("500");
    }

    @Test
    void theCurrentDelaysCostOnePointPerDay_upTo40() {
        Risk risk = CustomerRiskCalculator.compute(List.of(open("300", 12), open("200", 3), open("100", -5)),
                List.of(), null, TODAY);

        assertThat(risk.maxDaysLate()).isEqualTo(12);
        assertThat(risk.score()).isEqualTo(88);
        assertThat(risk.overdueInvoices()).isEqualTo(2);
        assertThat(risk.overdueAmount()).isEqualByComparingTo("500");
        assertThat(risk.outstanding()).isEqualByComparingTo("600");

        assertThat(CustomerRiskCalculator.compute(List.of(open("10", 90)), List.of(), null, TODAY).score())
                .isEqualTo(60);
    }

    @Test
    void thePastPaymentsCountForPunctualityAndAverageDelay() {
        // 2 of 4 paid late (15 points), average delay (0 + 0 + 10 + 30) / 4 = 10 days (10 points).
        Risk risk = CustomerRiskCalculator.compute(List.of(), List.of(paid(0), paid(-2), paid(10), paid(30)), null, TODAY);

        assertThat(risk.onTimeRate()).isEqualTo(50);
        assertThat(risk.averageDaysLate()).isEqualTo(10);
        assertThat(risk.score()).isEqualTo(75);
        assertThat(risk.level()).isEqualTo(Level.GOOD);
    }

    @Test
    void aBadPayerIsRisky() {
        // 40 (current) + 30 (all paid late) + 20 (average delay capped) + 10 (credit exceeded) = 100.
        Risk risk = CustomerRiskCalculator.compute(List.of(open("6000", 60)), List.of(paid(25), paid(45)),
                new BigDecimal("5000"), TODAY);

        assertThat(risk.score()).isZero();
        assertThat(risk.level()).isEqualTo(Level.RISKY);
        assertThat(risk.creditExceeded()).isTrue();
        assertThat(risk.availableCredit()).isEqualByComparingTo("-1000");
    }

    @Test
    void theLevelsChangeAt75And50() {
        assertThat(CustomerRiskCalculator.compute(List.of(open("1", 25)), List.of(), null, TODAY).level())
                .isEqualTo(Level.GOOD);
        assertThat(CustomerRiskCalculator.compute(List.of(open("1", 26)), List.of(), null, TODAY).level())
                .isEqualTo(Level.WATCH);
        assertThat(CustomerRiskCalculator.compute(List.of(open("1", 40)), List.of(paid(5), paid(5)), null, TODAY).score())
                .isEqualTo(25);
    }

    @Test
    void theCreditLeftIsTheLimitMinusWhatIsOwed() {
        Risk risk = CustomerRiskCalculator.compute(List.of(open("1200", -5), open("0", 10)), List.of(),
                new BigDecimal("5000"), TODAY);

        assertThat(risk.availableCredit()).isEqualByComparingTo("3800");
        assertThat(risk.creditExceeded()).isFalse();
        // A fully paid invoice still in the open statuses owes nothing and is not late.
        assertThat(risk.openInvoices()).isEqualTo(1);
        assertThat(risk.overdueInvoices()).isZero();
    }
}
