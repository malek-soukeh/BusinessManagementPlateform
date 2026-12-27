package com.businessmanagementplateform.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Body of POST /api/purchase-orders/{id}/receptions: what arrived, line by line. */
public record ReceivePurchaseRequest(
        @NotEmpty List<@Valid Item> items,
        @Size(max = 200) String note
) {

    public record Item(@NotNull Long itemId, @NotNull @Min(0) Integer quantity) {
    }
}
