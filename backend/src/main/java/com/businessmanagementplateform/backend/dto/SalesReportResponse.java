package com.businessmanagementplateform.backend.dto;

import com.businessmanagementplateform.backend.enums.SalesGranularity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Sales over a period, with one point per day or per month (empty periods are included with zero). */
public record SalesReportResponse(
        SalesGranularity granularity,
        LocalDate from,
        LocalDate to,
        List<SalesPointResponse> points,
        long invoiceCount,
        BigDecimal totalSales
) {
}
