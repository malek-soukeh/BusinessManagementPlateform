package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.dto.CustomerSalesResponse;
import com.businessmanagementplateform.backend.dto.OrdersByStatusResponse;
import com.businessmanagementplateform.backend.dto.ProductSalesResponse;
import com.businessmanagementplateform.backend.dto.SalesReportResponse;
import com.businessmanagementplateform.backend.dto.StockAlertResponse;
import com.businessmanagementplateform.backend.dto.VatReportResponse;
import com.businessmanagementplateform.backend.enums.SalesGranularity;
import com.businessmanagementplateform.backend.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Reports of the management: reserved to administrators and managers (see the permission matrix). */
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/sales")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public SalesReportResponse sales(
            @RequestParam(defaultValue = "DAY") SalesGranularity granularity,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reportService.salesByPeriod(granularity, from, to);
    }

    @GetMapping("/sales/products")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public List<ProductSalesResponse> salesByProduct(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reportService.productSales(from, to);
    }

    @GetMapping("/sales/customers")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public List<CustomerSalesResponse> salesByCustomer(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reportService.customerSales(from, to);
    }

    @GetMapping("/vat")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @io.swagger.v3.oas.annotations.Operation(summary = "TVA collectée par taux",
            description = "Factures de la période moins ses avoirs ; le mois en cours par défaut.")
    public VatReportResponse vat(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reportService.vat(from, to);
    }

    @GetMapping("/products/best-sellers")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public List<ProductSalesResponse> bestSellers(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "10") int limit) {
        return reportService.bestSellers(from, to, limit);
    }

    @GetMapping("/products/least-sold")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public List<ProductSalesResponse> leastSold(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "10") int limit) {
        return reportService.leastSold(from, to, limit);
    }

    @GetMapping("/products/stock-alerts")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public StockAlertResponse stockAlerts() {
        return reportService.stockAlerts();
    }

    @GetMapping("/orders/by-status")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public OrdersByStatusResponse ordersByStatus() {
        return reportService.ordersByStatus();
    }
}
