package com.businessmanagementplateform.backend.dto;

import java.time.Instant;

public record SupplierResponse(
        Long id,
        String name,
        String contactName,
        String email,
        String phone,
        String address,
        String taxNumber,
        String notes,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
