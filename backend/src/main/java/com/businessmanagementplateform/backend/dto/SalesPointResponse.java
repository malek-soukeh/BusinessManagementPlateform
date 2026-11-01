package com.businessmanagementplateform.backend.dto;

import java.math.BigDecimal;

/** One point of the sales chart: a day (yyyy-MM-dd) or a month (yyyy-MM). */
public record SalesPointResponse(String period, long invoiceCount, BigDecimal total) {
}
