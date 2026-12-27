package com.businessmanagementplateform.backend.service;

/**
 * Restock suggestion for one product.
 * <ul>
 *   <li>speed of sale: net units sold over the period, divided by its days;</li>
 *   <li>available: the stock minus what the pending orders will take at confirmation;</li>
 *   <li>incoming: ordered from the suppliers and not received yet (D55); it counts as if it were there, so
 *       that a product is not ordered twice;</li>
 *   <li>days left: available plus incoming, divided by the speed of sale (none when the product does not
 *       sell);</li>
 *   <li>suggested quantity: enough for the supplier lead time and the coverage, plus the minimum stock,
 *       minus what is available and incoming;</li>
 *   <li>CRITICAL: out of stock, or out before the supplier can deliver; SOON: at or under the minimum, or
 *       out within two weeks after the lead time; OK otherwise. A product nobody asks for (no sale, no
 *       pending order, no minimum) is always OK.</li>
 * </ul>
 */
public final class RestockCalculator {

    /** Margin after the lead time within which a stockout is "soon". */
    static final int SOON_MARGIN_DAYS = 14;

    private RestockCalculator() {
    }

    public enum Urgency { CRITICAL, SOON, OK }

    public record Suggestion(int available, double averageDailySales, Integer daysLeft, Urgency urgency,
                             int suggestedQuantity) {
    }

    public static Suggestion compute(int stock, int pending, int minimumStock, long soldUnits, int periodDays,
                                     int leadDays, int coverageDays) {
        return compute(stock, pending, 0, minimumStock, soldUnits, periodDays, leadDays, coverageDays);
    }

    public static Suggestion compute(int stock, int pending, int incoming, int minimumStock, long soldUnits,
                                     int periodDays, int leadDays, int coverageDays) {
        int available = stock - pending;
        int expected = available + Math.max(incoming, 0);
        double daily = Math.max(soldUnits, 0) / (double) periodDays;
        Integer daysLeft = daily > 0 ? (int) Math.floor(Math.max(expected, 0) / daily) : null;

        int target = (int) Math.ceil(daily * (leadDays + coverageDays)) + minimumStock;
        int suggested = Math.max(0, target - expected);

        boolean wanted = daily > 0 || pending > 0 || minimumStock > 0;
        Urgency urgency = Urgency.OK;
        if (wanted) {
            if (expected <= 0 || (daysLeft != null && daysLeft <= leadDays)) {
                urgency = Urgency.CRITICAL;
            } else if (expected <= minimumStock || (daysLeft != null && daysLeft <= leadDays + SOON_MARGIN_DAYS)) {
                urgency = Urgency.SOON;
            }
        }
        // A product flagged must come with something to order.
        if (urgency != Urgency.OK && suggested == 0) {
            suggested = 1;
        }
        return new Suggestion(available, daily, daysLeft, urgency, suggested);
    }
}
