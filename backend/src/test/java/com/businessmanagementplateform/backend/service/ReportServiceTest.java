package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.DailySalesRow;
import com.businessmanagementplateform.backend.dto.ProductSalesResponse;
import com.businessmanagementplateform.backend.dto.SalesPointResponse;
import com.businessmanagementplateform.backend.dto.SalesReportResponse;
import com.businessmanagementplateform.backend.dto.StockAlertResponse;
import com.businessmanagementplateform.backend.dto.OrdersByStatusResponse;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.enums.ProductStatus;
import com.businessmanagementplateform.backend.enums.SalesGranularity;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.InvalidRequestException;
import com.businessmanagementplateform.backend.repository.CreditNoteRepository;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.OrderRepository;
import com.businessmanagementplateform.backend.repository.SalesReportRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    /** Today is 31/10/2026 in Tunisia, so the default period starts on 02/10/2026. */
    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-10-31T10:00:00Z"), ZoneId.of("Africa/Tunis"));

    @Mock
    private SalesReportRepository salesReports;

    @Mock
    private OrderRepository orders;

    @Mock
    private InvoiceRepository invoices;

    @Mock
    private CreditNoteRepository creditNotes;

    private ReportService service;

    @BeforeEach
    void setUp() {
        service = new ReportService(salesReports, orders, invoices, creditNotes, CLOCK);
    }

    @Test
    void dailySalesFillsDaysWithoutInvoiceWithZero() {
        LocalDate from = LocalDate.of(2026, 10, 1);
        LocalDate to = LocalDate.of(2026, 10, 3);
        when(salesReports.dailySales(any(), eq(from), eq(to)))
                .thenReturn(List.of(new DailySalesRow(LocalDate.of(2026, 10, 2), 2L, new BigDecimal("100.000"))));

        SalesReportResponse report = service.salesByPeriod(SalesGranularity.DAY, from, to);

        assertThat(report.points()).hasSize(3);
        assertThat(report.points().get(0)).isEqualTo(new SalesPointResponse("2026-10-01", 0L, new BigDecimal("0.000")));
        assertThat(report.points().get(1)).isEqualTo(new SalesPointResponse("2026-10-02", 2L, new BigDecimal("100.000")));
        assertThat(report.invoiceCount()).isEqualTo(2L);
        assertThat(report.totalSales()).isEqualByComparingTo("100");
    }

    @Test
    void monthlySalesRollsDaysUpByMonth() {
        LocalDate from = LocalDate.of(2026, 9, 15);
        LocalDate to = LocalDate.of(2026, 10, 5);
        when(salesReports.dailySales(any(), eq(from), eq(to))).thenReturn(List.of(
                new DailySalesRow(LocalDate.of(2026, 9, 20), 1L, new BigDecimal("50.000")),
                new DailySalesRow(LocalDate.of(2026, 10, 1), 1L, new BigDecimal("30.000"))));

        SalesReportResponse report = service.salesByPeriod(SalesGranularity.MONTH, from, to);

        assertThat(report.points()).hasSize(2);
        assertThat(report.points().get(0).period()).isEqualTo("2026-09");
        assertThat(report.points().get(0).total()).isEqualByComparingTo("50");
        assertThat(report.points().get(1).period()).isEqualTo("2026-10");
        assertThat(report.points().get(1).total()).isEqualByComparingTo("30");
        assertThat(report.totalSales()).isEqualByComparingTo("80");
    }

    @Test
    void defaultDailyPeriodIsTheLast30Days() {
        when(salesReports.dailySales(any(), any(), any())).thenReturn(List.of());

        SalesReportResponse report = service.salesByPeriod(SalesGranularity.DAY, null, null);

        assertThat(report.from()).isEqualTo(LocalDate.of(2026, 10, 2));
        assertThat(report.to()).isEqualTo(LocalDate.of(2026, 10, 31));
        assertThat(report.points()).hasSize(30);
    }

    @Test
    void leastSoldIncludesActiveProductsWithoutSale() {
        Product sold = product(1L, "REF-A", "Laptop", 10, 2);
        Product idle = product(2L, "REF-B", "Souris", 5, 1);
        when(salesReports.productSales(any(), any(), any())).thenReturn(List.of(
                new ProductSalesResponse(1L, "REF-A", "Laptop", 4L, new BigDecimal("900.000"))));
        when(salesReports.findAllByStatus(ProductStatus.ACTIVE)).thenReturn(List.of(sold, idle));

        List<ProductSalesResponse> least = service.leastSold(null, null, 10);

        assertThat(least).hasSize(2);
        assertThat(least.get(0).productId()).isEqualTo(2L);
        assertThat(least.get(0).quantitySold()).isZero();
        assertThat(least.get(1).quantitySold()).isEqualTo(4L);
    }

    @Test
    void bestSellersAreSortedAndLimited() {
        when(salesReports.productSales(any(), any(), any())).thenReturn(List.of(
                new ProductSalesResponse(1L, "A", "A", 1L, BigDecimal.ONE),
                new ProductSalesResponse(2L, "B", "B", 7L, BigDecimal.ONE),
                new ProductSalesResponse(3L, "C", "C", 3L, BigDecimal.ONE)));

        List<ProductSalesResponse> best = service.bestSellers(null, null, 2);

        assertThat(best).hasSize(2);
        assertThat(best.get(0).quantitySold()).isEqualTo(7L);
        assertThat(best.get(1).quantitySold()).isEqualTo(3L);
    }

    @Test
    void limitIsClampedToAtLeastOne() {
        when(salesReports.productSales(any(), any(), any())).thenReturn(List.of(
                new ProductSalesResponse(1L, "A", "A", 1L, BigDecimal.ONE),
                new ProductSalesResponse(2L, "B", "B", 2L, BigDecimal.ONE)));

        assertThat(service.bestSellers(null, null, 0)).hasSize(1);
    }

    @Test
    void stockAlertsSeparateOutOfStockFromLowStock() {
        when(salesReports.findAllByStatus(ProductStatus.ACTIVE)).thenReturn(List.of(
                product(1L, "REF-OUT", "Rupture", 0, 5),
                product(2L, "REF-LOW", "Faible", 3, 5),
                product(3L, "REF-OK", "Suffisant", 10, 5)));

        StockAlertResponse alerts = service.stockAlerts();

        assertThat(alerts.outOfStock()).extracting("productId").containsExactly(1L);
        assertThat(alerts.lowStock()).extracting("productId").containsExactly(2L);
    }

    @Test
    void ordersByStatusCountsEveryStatus() {
        when(orders.countByStatus(any())).thenReturn(2L);

        OrdersByStatusResponse result = service.ordersByStatus();

        assertThat(result.counts()).hasSize(OrderStatus.values().length);
        assertThat(result.total()).isEqualTo(2L * OrderStatus.values().length);
    }

    private static Product product(Long id, String reference, String name, int quantity, int minimumStock) {
        return Product.builder().taxRate(new BigDecimal("19.00"))
                .id(id)
                .reference(reference)
                .name(name)
                .quantity(quantity)
                .minimumStock(minimumStock)
                .build();
    }

    // ---------- period bounds ----------

    @Test
    void aReversedPeriodIsRefused() {
        LocalDate from = LocalDate.of(2026, 10, 10);
        LocalDate to = LocalDate.of(2026, 10, 1);

        assertThatThrownBy(() -> service.salesByPeriod(SalesGranularity.DAY, from, to))
                .isInstanceOf(InvalidRequestException.class)
                .satisfies(error -> assertThat(((InvalidRequestException) error).getCode()).isEqualTo(ErrorCode.INVALID_PERIOD));
        assertThatThrownBy(() -> service.productSales(from, to)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> service.customerSales(from, to)).isInstanceOf(InvalidRequestException.class);
        verifyNoInteractions(salesReports);
    }

    @Test
    void theDailyViewCoversAtMost366Days() {
        LocalDate to = LocalDate.of(2026, 10, 31);
        when(salesReports.dailySales(any(), any(), any())).thenReturn(List.of());

        assertThat(service.salesByPeriod(SalesGranularity.DAY, to.minusDays(365), to).points()).hasSize(366);
        assertThatThrownBy(() -> service.salesByPeriod(SalesGranularity.DAY, to.minusDays(366), to))
                .isInstanceOf(InvalidRequestException.class)
                .satisfies(error -> assertThat(((InvalidRequestException) error).getCode()).isEqualTo(ErrorCode.PERIOD_TOO_LONG));
    }

    @Test
    void theMonthlyViewAndTheRankingsCoverAtMost60Months() {
        LocalDate to = LocalDate.of(2026, 10, 31);
        LocalDate sixtyMonths = LocalDate.of(2021, 11, 1);
        LocalDate sixtyOneMonths = LocalDate.of(2021, 10, 1);
        when(salesReports.dailySales(any(), any(), any())).thenReturn(List.of());

        assertThat(service.salesByPeriod(SalesGranularity.MONTH, sixtyMonths, to).points()).hasSize(60);
        assertThatThrownBy(() -> service.salesByPeriod(SalesGranularity.MONTH, sixtyOneMonths, to))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> service.productSales(sixtyOneMonths, to)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> service.customerSales(sixtyOneMonths, to)).isInstanceOf(InvalidRequestException.class);
    }
}
