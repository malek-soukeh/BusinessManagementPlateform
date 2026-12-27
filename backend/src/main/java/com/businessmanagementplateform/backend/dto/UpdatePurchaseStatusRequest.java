package com.businessmanagementplateform.backend.dto;

import com.businessmanagementplateform.backend.enums.PurchaseOrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record UpdatePurchaseStatusRequest(
        @NotNull @Schema(description = "SENT, CANCELLED ou CLOSED.", example = "SENT") PurchaseOrderStatus status
) {
}
