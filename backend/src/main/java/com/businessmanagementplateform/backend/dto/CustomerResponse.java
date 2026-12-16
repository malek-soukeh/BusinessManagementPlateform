package com.businessmanagementplateform.backend.dto;

import java.time.Instant;
import java.math.BigDecimal;

public record CustomerResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        String address,
        String company,
        String taxNumber,
        String status,
        BigDecimal creditLimit,
        Instant createdAt,
        Instant updatedAt
) {
}