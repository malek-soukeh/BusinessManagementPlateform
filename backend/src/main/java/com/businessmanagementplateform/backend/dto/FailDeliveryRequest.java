package com.businessmanagementplateform.backend.dto;

import com.businessmanagementplateform.backend.enums.DeliveryFailureReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of POST /api/deliveries/{id}/fail. */
public record FailDeliveryRequest(@NotNull DeliveryFailureReason reason, @Size(max = 500) String note) {
}
