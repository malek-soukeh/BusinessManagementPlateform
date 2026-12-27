package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CustomerSalesResponse;
import com.businessmanagementplateform.backend.dto.DailySalesRow;
import com.businessmanagementplateform.backend.dto.OrdersByStatusResponse;
import com.businessmanagementplateform.backend.dto.ProductSalesResponse;
import com.businessmanagementplateform.backend.dto.SalesPointResponse;
import com.businessmanagementplateform.backend.dto.SalesReportResponse;
import com.businessmanagementplateform.backend.dto.StockAlertResponse;
import com.businessmanagementplateform.backend.dto.StockItemResponse;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.enums.ProductStatus;
import com.businessmanagementplateform.backend.enums.SalesGranularity;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.InvalidRequestException;
import com.businessmanagementplateform.backend.repository.OrderRepository;
import com.businessmanagementplateform.backend.dto.VatReportResponse;
import com.businessmanagementplateform.backend.repository.VatRow;
import com.businessmanagementplateform.backend.repository.CreditNoteRepository;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.SalesReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Business reports of the management. A sale is an invoice that was issued (ISSUED or PAID):
 * the same basis as the revenue of the dashboard. Cancelled and draft invoices are ignored.
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    static final List<InvoiceStatus> SALES_STATUSES =
            List.of(InvoiceStatus.ISSUED, InvoiceStatus.PAID);

    /** Default period: today and the 29 days before, 30 days in all. */
    static final int DEFAULT_DAY_RANGE = 29;
    /** Default period for the monthly view: 12 months including the current one. */
    static final int DEFAULT_MONTH_RANGE = 11;
    static final int MAX_LIMIT = 50;
    /** The daily view returns one point per day: the period is bounded to keep the answer small. */
    static final int MAX_DAYS = 366;
    /** The monthly view and the product / customer rankings cover at most five years. */
    static final int MAX_MONTHS = 60;

    private final SalesReportRepository salesReports;
    private final OrderRepository orders;
    private final InvoiceRepository invoices;
    private final CreditNoteRepository creditNotes;
    private final Clock clock;

    @Transactional(readOnly = true)
    public SalesReportResponse salesByPeriod(SalesGranularity granularity, LocalDate from, LocalDate to) {
        LocalDate end = endOf(to);
        LocalDate start = from != null
                ? from
                : (granularity == SalesGranularity.MONTH
                        ? end.minusMonths(DEFAULT_MONTH_RANGE).withDayOfMonth(1)
                        : startOf(null, end));
        checkPeriod(start, end, granularity);

        List<DailySalesRow> rows = salesReports.dailySales(SALES_STATUSES, start, end);
        List<SalesPointResponse> points = granularity == SalesGranularity.MONTH
                ? monthlyPoints(start, end, rows)
                : dailyPoints(start, end, rows);

        long count = points.stream().mapToLong(SalesPointResponse::invoiceCount).sum();
        BigDecimal total = points.stream()
                .map(SalesPointResponse::total)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new SalesReportResponse(granularity, start, end, points, count, money(total));
    }

    /** Sales per product, the best sellers first. */
    @Transactional(readOnly = true)
    public List<ProductSalesResponse> productSales(LocalDate from, LocalDate to) {
        LocalDate end = endOf(to);
        LocalDate start = startOf(from, end);
        checkPeriod(start, end, SalesGranularity.MONTH);
        return salesReports.productSales(SALES_STATUSES, start, end).stream()
                .sorted(Comparator.comparing(ProductSalesResponse::quantitySold, Comparator.reverseOrder()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProductSalesResponse> bestSellers(LocalDate from, LocalDate to, int limit) {
        return productSales(from, to).stream()
                .limit(clampLimit(limit))
                .toList();
    }

    /**
     * The least sold active products. A product without any sale in the period is included with zero,
     * otherwise the products that do not sell would never appear in the list.
     */
    @Transactional(readOnly = true)
    public List<ProductSalesResponse> leastSold(LocalDate from, LocalDate to, int limit) {
        Map<Long, ProductSalesResponse> sold = productSales(from, to).stream()
                .collect(Collectors.toMap(ProductSalesResponse::productId, Function.identity()));

        return salesReports.findAllByStatus(ProductStatus.ACTIVE).stream()
                .map(product -> sold.getOrDefault(product.getId(), new ProductSalesResponse(
                        product.getId(), product.getReference(), product.getName(), 0L, BigDecimal.ZERO)))
                .sorted(Comparator.comparing(ProductSalesResponse::quantitySold)
                        .thenComparing(ProductSalesResponse::name))
                .limit(clampLimit(limit))
                .toList();
    }

    /** Sales per customer, the highest totals first. */
    @Transactional(readOnly = true)
    public List<CustomerSalesResponse> customerSales(LocalDate from, LocalDate to) {
        LocalDate end = endOf(to);
        LocalDate start = startOf(from, end);
        checkPeriod(start, end, SalesGranularity.MONTH);
        return salesReports.customerSales(SALES_STATUSES, start, end).stream()
                .sorted(Comparator.comparing(CustomerSalesResponse::total, Comparator.reverseOrder()))
                .toList();
    }

    /** VAT of the invoices of the period less the one of its credit notes, by rate (the current month by default). */
    @Transactional(readOnly = true)
    public VatReportResponse vat(LocalDate from, LocalDate to) {
        LocalDate end = endOf(to);
        LocalDate start = from != null ? from : end.withDayOfMonth(1);
        checkPeriod(start, end, SalesGranularity.MONTH);
        Map<BigDecimal, VatRow> invoiced = byRate(invoices.sumVatByRate(start, end));
        Map<BigDecimal, VatRow> credited = byRate(creditNotes.sumVatByRate(start, end));
        java.util.TreeSet<BigDecimal> rates = new java.util.TreeSet<>(java.util.Comparator.reverseOrder());
        rates.addAll(invoiced.keySet());
        rates.addAll(credited.keySet());
        List<VatReportResponse.Rate> rows = rates.stream().map(rate -> {
            BigDecimal invoicedTaxable = amount(invoiced.get(rate), VatRow::getTaxable);
            BigDecimal invoicedTax = amount(invoiced.get(rate), VatRow::getTaxAmount);
            BigDecimal creditedTaxable = amount(credited.get(rate), VatRow::getTaxable);
            BigDecimal creditedTax = amount(credited.get(rate), VatRow::getTaxAmount);
            return new VatReportResponse.Rate(rate, invoicedTaxable, invoicedTax, creditedTaxable, creditedTax,
                    invoicedTaxable.subtract(creditedTaxable), invoicedTax.subtract(creditedTax));
        }).toList();
        return new VatReportResponse(start, end, rows,
                rows.stream().map(VatReportResponse.Rate::taxable).reduce(BigDecimal.ZERO.setScale(3), BigDecimal::add),
                rows.stream().map(VatReportResponse.Rate::taxAmount).reduce(BigDecimal.ZERO.setScale(3), BigDecimal::add));
    }

    private static Map<BigDecimal, VatRow> byRate(List<VatRow> rows) {
        return rows.stream().collect(java.util.stream.Collectors.toMap(
                row -> row.getRate().setScale(2, java.math.RoundingMode.HALF_UP), row -> row));
    }

    private static BigDecimal amount(VatRow row, java.util.function.Function<VatRow, BigDecimal> field) {
        return row == null || field.apply(row) == null ? BigDecimal.ZERO.setScale(3)
                : field.apply(row).setScale(3, java.math.RoundingMode.HALF_UP);
    }

    /** Active products out of stock, and active products at or under their minimum stock. */
    @Transactional(readOnly = true)
    public StockAlertResponse stockAlerts() {
        List<Product> active = salesReports.findAllByStatus(ProductStatus.ACTIVE);

        List<StockItemResponse> outOfStock = active.stream()
                .filter(product -> product.getQuantity() <= 0)
                .map(this::stockItem)
                .sorted(Comparator.comparing(StockItemResponse::reference))
                .toList();

        List<StockItemResponse> lowStock = active.stream()
                .filter(product -> product.getQuantity() > 0 && product.getQuantity() <= product.getMinimumStock())
                .map(this::stockItem)
                .sorted(Comparator.comparingInt(StockItemResponse::quantity))
                .toList();

        return new StockAlertResponse(outOfStock, lowStock);
    }

    /** Number of orders per status, over all dates (the current state of the order book). */
    @Transactional(readOnly = true)
    public OrdersByStatusResponse ordersByStatus() {
        Map<String, Long> counts = new LinkedHashMap<>();
        long total = 0;
        for (OrderStatus status : OrderStatus.values()) {
            long count = orders.countByStatus(status);
            counts.put(status.name(), count);
            total += count;
        }
        return new OrdersByStatusResponse(counts, total);
    }

    /** One point per day of the period, days without invoice included with zero. */
    private List<SalesPointResponse> dailyPoints(LocalDate start, LocalDate end, List<DailySalesRow> rows) {
        Map<LocalDate, DailySalesRow> byDay = rows.stream()
                .collect(Collectors.toMap(DailySalesRow::day, Function.identity(), (a, b) -> a));

        List<SalesPointResponse> points = new ArrayList<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            DailySalesRow row = byDay.get(day);
            points.add(new SalesPointResponse(
                    day.toString(),
                    row == null ? 0L : row.invoiceCount(),
                    money(row == null ? null : row.total())));
        }
        return points;
    }

    /** Daily rows rolled up by month, months without invoice included with zero. */
    private List<SalesPointResponse> monthlyPoints(LocalDate start, LocalDate end, List<DailySalesRow> rows) {
        Map<YearMonth, Long> counts = new HashMap<>();
        Map<YearMonth, BigDecimal> totals = new HashMap<>();
        for (DailySalesRow row : rows) {
            YearMonth month = YearMonth.from(row.day());
            counts.merge(month, row.invoiceCount(), Long::sum);
            totals.merge(month, row.total(), BigDecimal::add);
        }

        List<SalesPointResponse> points = new ArrayList<>();
        YearMonth last = YearMonth.from(end);
        for (YearMonth month = YearMonth.from(start); !month.isAfter(last); month = month.plusMonths(1)) {
            points.add(new SalesPointResponse(
                    month.toString(),
                    counts.getOrDefault(month, 0L),
                    money(totals.getOrDefault(month, BigDecimal.ZERO))));
        }
        return points;
    }

    private StockItemResponse stockItem(Product product) {
        return new StockItemResponse(product.getId(), product.getReference(), product.getName(),
                product.getQuantity(), product.getMinimumStock());
    }

    /**
     * Refuses a reversed period, and a period longer than the report allows (the same bounds as the
     * screen: {@value #MAX_DAYS} days per day, {@value #MAX_MONTHS} months per month).
     */
    private void checkPeriod(LocalDate start, LocalDate end, SalesGranularity granularity) {
        if (start.isAfter(end)) {
            throw new InvalidRequestException(ErrorCode.INVALID_PERIOD,
                    "The start of the period (" + start + ") is after its end (" + end + ")");
        }
        if (granularity == SalesGranularity.DAY) {
            long days = ChronoUnit.DAYS.between(start, end) + 1;
            if (days > MAX_DAYS) {
                throw new InvalidRequestException(ErrorCode.PERIOD_TOO_LONG,
                        "The daily report covers at most " + MAX_DAYS + " days, " + days + " asked");
            }
        } else {
            long months = ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(end)) + 1;
            if (months > MAX_MONTHS) {
                throw new InvalidRequestException(ErrorCode.PERIOD_TOO_LONG,
                        "The report covers at most " + MAX_MONTHS + " months, " + months + " asked");
            }
        }
    }

    private LocalDate endOf(LocalDate to) {
        return to != null ? to : LocalDate.now(clock);
    }

    private LocalDate startOf(LocalDate from, LocalDate end) {
        return from != null ? from : end.minusDays(DEFAULT_DAY_RANGE);
    }

    private int clampLimit(int limit) {
        return Math.max(1, Math.min(limit, MAX_LIMIT));
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(3, RoundingMode.HALF_UP);
    }
}
