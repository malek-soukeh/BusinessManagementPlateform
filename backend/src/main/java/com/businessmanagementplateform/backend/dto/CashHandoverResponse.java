package com.businessmanagementplateform.backend.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record CashHandoverResponse(
        Long id,
        Long courierId,
        String courierName,
        String receivedBy,
        Instant handedAt,
        BigDecimal expectedCash,
        BigDecimal receivedCash,
        BigDecimal difference,
        Integer checkCount,
        BigDecimal checkAmount,
        String note
) {
}
