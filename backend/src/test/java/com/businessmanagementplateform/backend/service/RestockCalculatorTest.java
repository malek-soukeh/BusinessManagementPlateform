package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.service.RestockCalculator.Suggestion;
import com.businessmanagementplateform.backend.service.RestockCalculator.Urgency;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RestockCalculatorTest {

    /** 90 days observed, 7 days of lead time, 30 days of coverage. */
    private static Suggestion compute(int stock, int pending, int minimum, long sold) {
        return RestockCalculator.compute(stock, pending, minimum, sold, 90, 7, 30);
    }

    @Test
    void aProductThatSellsWellIsOrderedBeforeItRunsOut() {
        // 180 sold in 90 days = 2 a day; 40 in stock -> 20 days left.
        Suggestion suggestion = compute(40, 0, 5, 180);

        assertThat(suggestion.averageDailySales()).isEqualTo(2.0);
        assertThat(suggestion.daysLeft()).isEqualTo(20);
        assertThat(suggestion.urgency()).isEqualTo(Urgency.SOON);
        // 2 x (7 + 30) + 5 - 40
        assertThat(suggestion.suggestedQuantity()).isEqualTo(39);
    }

    @Test
    void aProductThatRunsOutBeforeTheSupplierDeliversIsCritical() {
        Suggestion suggestion = compute(10, 0, 0, 180);

        assertThat(suggestion.daysLeft()).isEqualTo(5);
        assertThat(suggestion.urgency()).isEqualTo(Urgency.CRITICAL);
        assertThat(suggestion.suggestedQuantity()).isEqualTo(64);
    }

    @Test
    void thePendingOrdersAreTakenFromTheStock() {
        Suggestion suggestion = compute(30, 35, 0, 0);

        assertThat(suggestion.available()).isEqualTo(-5);
        assertThat(suggestion.daysLeft()).isNull();
        assertThat(suggestion.urgency()).isEqualTo(Urgency.CRITICAL);
        assertThat(suggestion.suggestedQuantity()).isEqualTo(5);
    }

    @Test
    void aProductUnderItsMinimumIsToOrderSoon_evenWithoutSales() {
        Suggestion suggestion = compute(3, 0, 5, 0);

        assertThat(suggestion.urgency()).isEqualTo(Urgency.SOON);
        assertThat(suggestion.suggestedQuantity()).isEqualTo(2);

        // Exactly at the minimum: flagged, with at least one unit to order.
        assertThat(compute(5, 0, 5, 0).suggestedQuantity()).isEqualTo(1);
    }

    @Test
    void aWellStockedProductOrOneNobodyAsksForIsLeftAlone() {
        assertThat(compute(500, 0, 5, 90).urgency()).isEqualTo(Urgency.OK);
        // Out of stock but no sale, no pending order, no minimum: a dormant product.
        assertThat(compute(0, 0, 0, 0).urgency()).isEqualTo(Urgency.OK);
    }

    @Test
    void moreReturnsThanSalesCountAsNoSale() {
        Suggestion suggestion = compute(10, 0, 0, -4);

        assertThat(suggestion.averageDailySales()).isZero();
        assertThat(suggestion.urgency()).isEqualTo(Urgency.OK);
    }

    @Test
    void whatIsAlreadyOrderedFromTheSupplierIsNotOrderedAgain() {
        // 2 a day, 10 in stock: critical; target 2 x 37 = 74, so 64 to order.
        Suggestion without = compute(10, 0, 0, 180);
        assertThat(without.urgency()).isEqualTo(Urgency.CRITICAL);
        assertThat(without.suggestedQuantity()).isEqualTo(64);

        // 30 more on the way: 40 expected, 20 days, only 34 more to order.
        Suggestion ordered = RestockCalculator.compute(10, 0, 30, 0, 180, 90, 7, 30);
        assertThat(ordered.available()).isEqualTo(10);
        assertThat(ordered.daysLeft()).isEqualTo(20);
        assertThat(ordered.urgency()).isEqualTo(Urgency.SOON);
        assertThat(ordered.suggestedQuantity()).isEqualTo(34);

        // Enough on the way: nothing to do.
        assertThat(RestockCalculator.compute(10, 0, 100, 0, 180, 90, 7, 30).urgency()).isEqualTo(Urgency.OK);
    }
}
