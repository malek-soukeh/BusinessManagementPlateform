package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.entity.TaxLine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * VAT of a sale whose lines have different rates (D50). The amounts excluding tax are added up by rate, the
 * discount of the whole document is shared between the rates in proportion (the last rate, the lowest, takes the
 * rounding), then the VAT of each rate is rounded half up to the millime. The frontend computes it the same way.
 */
public final class Vat {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** An amount excluding tax at a rate (a line of an order or a quote). */
    public record Base(BigDecimal rate, BigDecimal amount) {
    }

    /** The VAT by rate, from the highest rate, and its totals. */
    public record Breakdown(List<TaxLine> lines) {

        public BigDecimal taxable() {
            return lines.stream().map(TaxLine::getTaxable).reduce(money(BigDecimal.ZERO), BigDecimal::add);
        }

        public BigDecimal tax() {
            return lines.stream().map(TaxLine::getTaxAmount).reduce(money(BigDecimal.ZERO), BigDecimal::add);
        }

        /** The rate when there is only one, null otherwise. */
        public BigDecimal singleRate() {
            return lines.size() == 1 ? lines.get(0).getRate() : null;
        }
    }

    private Vat() {
    }

    public static Breakdown of(Collection<Base> bases, BigDecimal discount) {
        Map<BigDecimal, BigDecimal> byRate = new TreeMap<>(Comparator.reverseOrder());
        for (Base base : bases) {
            byRate.merge(base.rate().setScale(2, RoundingMode.HALF_UP), base.amount(), BigDecimal::add);
        }
        BigDecimal gross = byRate.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal toShare = discount == null ? BigDecimal.ZERO : discount;
        BigDecimal shared = BigDecimal.ZERO;
        List<TaxLine> lines = new ArrayList<>();
        int left = byRate.size();
        for (Map.Entry<BigDecimal, BigDecimal> entry : byRate.entrySet()) {
            BigDecimal share = --left == 0 ? toShare.subtract(shared)
                    : gross.signum() == 0 ? BigDecimal.ZERO
                    : toShare.multiply(entry.getValue()).divide(gross, 3, RoundingMode.HALF_UP);
            shared = shared.add(share);
            BigDecimal taxable = money(entry.getValue().subtract(share));
            BigDecimal tax = taxable.multiply(entry.getKey()).divide(HUNDRED, 3, RoundingMode.HALF_UP);
            lines.add(new TaxLine(entry.getKey(), taxable, tax));
        }
        return new Breakdown(List.copyOf(lines));
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(3, RoundingMode.HALF_UP);
    }
}
