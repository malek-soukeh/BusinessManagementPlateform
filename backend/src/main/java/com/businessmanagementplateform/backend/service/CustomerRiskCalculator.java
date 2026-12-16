package com.businessmanagementplateform.backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Payment risk of a customer, from 0 (worst) to 100 (best). Penalties:
 * <ul>
 *   <li>current delays: one point per day of the longest delay of an unpaid invoice, at most 40;</li>
 *   <li>punctuality: up to 30 points, in proportion of the past invoices paid after their due date;</li>
 *   <li>past delays: one point per day of the average delay of the past payments, at most 20;</li>
 *   <li>credit limit exceeded: 10 points.</li>
 * </ul>
 * 75 and more: GOOD; 50 to 74: WATCH; below: RISKY. A customer without any invoice is NEW.
 */
public final class CustomerRiskCalculator {

    static final int GOOD_FROM = 75;
    static final int WATCH_FROM = 50;

    private CustomerRiskCalculator() {
    }

    public enum Level { NEW, GOOD, WATCH, RISKY }

    /** An issued or overdue invoice, with what is left to pay. */
    public record OpenInvoice(BigDecimal remaining, LocalDate dueDate) {
    }

    /** A paid invoice: its due date and the date of its last payment. */
    public record PaidInvoice(LocalDate dueDate, LocalDate paidOn) {
    }

    public record Risk(Level level, Integer score, int openInvoices, BigDecimal outstanding, int overdueInvoices,
                       BigDecimal overdueAmount, int maxDaysLate, int paidInvoices, Integer onTimeRate,
                       Integer averageDaysLate, BigDecimal creditLimit, BigDecimal availableCredit,
                       boolean creditExceeded) {
    }

    public static Risk compute(List<OpenInvoice> open, List<PaidInvoice> paid, BigDecimal creditLimit, LocalDate today) {
        BigDecimal outstanding = BigDecimal.ZERO.setScale(3);
        BigDecimal overdueAmount = BigDecimal.ZERO.setScale(3);
        int openCount = 0;
        int overdueCount = 0;
        int maxDaysLate = 0;
        for (OpenInvoice invoice : open) {
            if (invoice.remaining().signum() <= 0) {
                continue;
            }
            openCount++;
            outstanding = outstanding.add(invoice.remaining());
            long late = ChronoUnit.DAYS.between(invoice.dueDate(), today);
            if (late > 0) {
                overdueCount++;
                overdueAmount = overdueAmount.add(invoice.remaining());
                maxDaysLate = (int) Math.max(maxDaysLate, late);
            }
        }

        int paidCount = paid.size();
        int lateCount = 0;
        long totalDaysLate = 0;
        for (PaidInvoice invoice : paid) {
            long late = Math.max(ChronoUnit.DAYS.between(invoice.dueDate(), invoice.paidOn()), 0);
            if (late > 0) {
                lateCount++;
            }
            totalDaysLate += late;
        }
        Integer onTimeRate = paidCount == 0 ? null : (int) Math.round((paidCount - lateCount) * 100.0 / paidCount);
        Integer averageDaysLate = paidCount == 0 ? null : (int) Math.round((double) totalDaysLate / paidCount);

        BigDecimal availableCredit = creditLimit == null ? null : creditLimit.subtract(outstanding);
        boolean creditExceeded = creditLimit != null && outstanding.compareTo(creditLimit) > 0;

        Integer score = null;
        Level level = Level.NEW;
        if (openCount > 0 || paidCount > 0) {
            int penalty = Math.min(40, maxDaysLate);
            if (paidCount > 0) {
                penalty += (int) Math.round(lateCount * 30.0 / paidCount);
                penalty += Math.min(20, averageDaysLate);
            }
            if (creditExceeded) {
                penalty += 10;
            }
            score = Math.max(0, 100 - penalty);
            level = score >= GOOD_FROM ? Level.GOOD : score >= WATCH_FROM ? Level.WATCH : Level.RISKY;
        }

        return new Risk(level, score, openCount, outstanding, overdueCount, overdueAmount, maxDaysLate, paidCount,
                onTimeRate, averageDaysLate, creditLimit, availableCredit, creditExceeded);
    }
}
