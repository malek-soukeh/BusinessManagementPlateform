package com.businessmanagementplateform.backend.service;

import java.time.Instant;
import com.businessmanagementplateform.backend.dto.CashForecastResponse;
import com.businessmanagementplateform.backend.dto.CashForecastResponse.ExpectedPayment;
import com.businessmanagementplateform.backend.dto.CashForecastResponse.Week;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.InvalidRequestException;
import com.businessmanagementplateform.backend.repository.InvoicePaidAmount;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.PaidInvoiceRow;
import com.businessmanagementplateform.backend.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Cash forecast of the unpaid invoices. Each one is expected on its due date plus the usual delay of its
 * customer (average delay of his past payments, 0 without history); an invoice whose expected date is
 * already past is counted apart, as overdue. The weeks run from Monday to Sunday, from the current one.
 */
@Service
@RequiredArgsConstructor
public class CashForecastService {

    static final int DEFAULT_WEEKS = 13;
    static final int MIN_WEEKS = 4;
    static final int MAX_WEEKS = 26;

    private static final List<InvoiceStatus> OPEN = List.of(InvoiceStatus.ISSUED, InvoiceStatus.OVERDUE);

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public CashForecastResponse forecast(Integer requestedWeeks) {
        int weeks = requestedWeeks == null ? DEFAULT_WEEKS : requestedWeeks;
        if (weeks < MIN_WEEKS || weeks > MAX_WEEKS) {
            throw new InvalidRequestException(ErrorCode.INVALID_PARAMETER,
                    "Invalid value for parameter 'weeks': from " + MIN_WEEKS + " to " + MAX_WEEKS);
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate firstMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate horizonEnd = firstMonday.plusWeeks(weeks).minusDays(1);
        LocalDate thisSunday = firstMonday.plusDays(6);
        LocalDate in30Days = today.plusDays(29);

        List<ExpectedPayment> payments = expectedPayments(today);

        BigDecimal overdue = zero();
        int overdueCount = 0;
        BigDecimal thisWeek = zero();
        BigDecimal next30 = zero();
        BigDecimal horizon = zero();
        BigDecimal later = zero();
        BigDecimal[] weekAmounts = new BigDecimal[weeks];
        int[] weekCounts = new int[weeks];
        java.util.Arrays.fill(weekAmounts, zero());

        for (ExpectedPayment payment : payments) {
            BigDecimal amount = payment.remaining();
            LocalDate expected = payment.expectedDate();
            if (payment.overdue()) {
                overdue = overdue.add(amount);
                overdueCount++;
                continue;
            }
            if (!expected.isAfter(thisSunday)) {
                thisWeek = thisWeek.add(amount);
            }
            if (!expected.isAfter(in30Days)) {
                next30 = next30.add(amount);
            }
            if (expected.isAfter(horizonEnd)) {
                later = later.add(amount);
                continue;
            }
            int week = (int) (ChronoUnit.DAYS.between(firstMonday, expected) / 7);
            weekAmounts[week] = weekAmounts[week].add(amount);
            weekCounts[week]++;
            horizon = horizon.add(amount);
        }

        List<Week> weekly = new ArrayList<>();
        for (int i = 0; i < weeks; i++) {
            LocalDate start = firstMonday.plusWeeks(i);
            weekly.add(new Week(start, start.plusDays(6), weekAmounts[i], weekCounts[i]));
        }

        Instant monthStart = today.withDayOfMonth(1).atStartOfDay(clock.getZone()).toInstant();
        BigDecimal collected = money(paymentRepository.sumAmountSince(monthStart))
                .subtract(money(paymentRepository.sumRefundsSince(monthStart)));

        return new CashForecastResponse(today, horizonEnd, weeks, overdue, overdueCount, thisWeek, next30, horizon,
                later, money(collected), weekly, payments);
    }

    /** Every unpaid invoice with what it should bring and when: overdue first, then by expected date. */
    private List<ExpectedPayment> expectedPayments(LocalDate today) {
        List<Invoice> invoices = invoiceRepository.findByStatusIn(OPEN);
        if (invoices.isEmpty()) {
            return List.of();
        }

        Map<Long, BigDecimal> paid = new HashMap<>();
        for (InvoicePaidAmount row : paymentRepository.sumAmountByInvoiceIds(
                invoices.stream().map(Invoice::getId).toList())) {
            paid.put(row.getInvoiceId(), row.getPaidAmount());
        }
        Set<Long> customerIds = invoices.stream()
                .map(invoice -> invoice.getOrder().getCustomer().getId())
                .collect(Collectors.toSet());
        Map<Long, Integer> delays = usualDelays(paymentRepository.findPaidInvoicesByCustomers(customerIds));

        List<ExpectedPayment> payments = new ArrayList<>();
        for (Invoice invoice : invoices) {
            BigDecimal remaining = invoice.getNetTotal()
                    .subtract(paid.getOrDefault(invoice.getId(), BigDecimal.ZERO)).max(BigDecimal.ZERO);
            if (remaining.signum() <= 0) {
                continue;
            }
            Customer customer = invoice.getOrder().getCustomer();
            int delay = delays.getOrDefault(customer.getId(), 0);
            LocalDate expected = invoice.getDueDate().plusDays(delay);
            payments.add(new ExpectedPayment(invoice.getId(), invoice.getInvoiceNumber(), customer.getId(),
                    customer.getFirstName() + " " + customer.getLastName(), money(remaining), invoice.getDueDate(),
                    expected, delay, expected.isBefore(today)));
        }
        payments.sort(Comparator.comparing(ExpectedPayment::overdue).reversed()
                .thenComparing(ExpectedPayment::expectedDate)
                .thenComparing(ExpectedPayment::invoiceNumber));
        return payments;
    }

    /** Average delay in days of the past payments of each customer (an early payment counts as 0). */
    private Map<Long, Integer> usualDelays(List<PaidInvoiceRow> rows) {
        Map<Long, long[]> sums = new HashMap<>();
        for (PaidInvoiceRow row : rows) {
            LocalDate paidOn = LocalDate.ofInstant(row.getPaidAt(), clock.getZone());
            long late = Math.max(ChronoUnit.DAYS.between(row.getDueDate(), paidOn), 0);
            long[] sum = sums.computeIfAbsent(row.getCustomerId(), id -> new long[2]);
            sum[0] += late;
            sum[1]++;
        }
        Map<Long, Integer> delays = new HashMap<>();
        sums.forEach((id, sum) -> delays.put(id, (int) Math.round((double) sum[0] / sum[1])));
        return delays;
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(3);
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(3, RoundingMode.HALF_UP);
    }
}
