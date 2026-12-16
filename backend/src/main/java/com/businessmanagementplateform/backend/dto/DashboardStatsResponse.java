package com.businessmanagementplateform.backend.dto;

import java.math.BigDecimal;
import java.util.Map;

public record DashboardStatsResponse(
        long totalCustomers,
        long totalProducts,
        long lowStockProducts,
        long totalOrders,
        long pendingOrders,
        Map<String, Long> ordersByStatus,
        long unpaidInvoices,
        long overdueInvoices,
        BigDecimal totalRevenue,
        BigDecimal totalCollected,
        BigDecimal totalOutstanding,
        /** Quotes still in progress: draft, sent or accepted (not yet turned into an order). */
        long openQuotes,
        /**
         * Share of the decided quotes that became an order, in percent: converted / (converted + rejected
         * + expired). Null while no quote has been decided.
         */
        Integer quoteConversionRate
) {
}