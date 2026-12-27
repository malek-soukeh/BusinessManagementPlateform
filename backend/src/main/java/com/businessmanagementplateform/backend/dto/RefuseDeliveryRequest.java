package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Body of POST /api/deliveries/{id}/refusal: the units the customer does not take. */
public record RefuseDeliveryRequest(
        @NotBlank @Size(max = 255)
        @Schema(description = "Pourquoi le client refuse.", example = "Carton abîmé")
        String reason,

        @NotEmpty @Size(max = 200)
        List<@NotNull @Valid Item> items
) {

    public record Item(@NotNull Long orderItemId, @NotNull @Min(1) Integer quantity) {
    }
}
