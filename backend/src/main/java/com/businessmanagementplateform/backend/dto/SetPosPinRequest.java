package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Body of PUT /api/auth/pos-pin: the current password proves it is the owner of the account. */
public record SetPosPinRequest(
        @NotBlank String currentPassword,
        @NotBlank @Pattern(regexp = "\\d{4,6}", message = "must be 4 to 6 digits")
        @Schema(description = "4 à 6 chiffres.", example = "4821") String pin
) {
}
