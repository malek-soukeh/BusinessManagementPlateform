package com.businessmanagementplateform.backend.dto;

import java.time.Instant;

public record CompanySettingsResponse(
        String name,
        String address,
        String taxNumber,
        String phone,
        String email,
        String bankAccount,
        Instant updatedAt
) {
}
