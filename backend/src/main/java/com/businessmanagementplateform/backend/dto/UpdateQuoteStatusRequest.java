package com.businessmanagementplateform.backend.dto;

import com.businessmanagementplateform.backend.enums.QuoteStatus;
import jakarta.validation.constraints.NotNull;

/** Body of PATCH /api/quotes/{id}/status: SENT, ACCEPTED or REJECTED. */
public record UpdateQuoteStatusRequest(
        @NotNull
        QuoteStatus status
) {
}
