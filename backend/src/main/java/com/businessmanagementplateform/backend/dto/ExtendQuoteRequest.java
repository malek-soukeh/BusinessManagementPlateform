package com.businessmanagementplateform.backend.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** Body of POST /api/quotes/{id}/extend. */
public record ExtendQuoteRequest(@NotNull LocalDate validUntil) {
}
