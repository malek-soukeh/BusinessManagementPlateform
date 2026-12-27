package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST /api/sales/{id}/cancel. A cashier adds the manager who agrees and his PIN (D54). */
public record CancelSaleRequest(
        @NotBlank @Size(max = 255) String reason,
        @Schema(description = "Le responsable qui accepte ; pour un caissier seulement.", nullable = true) Long approverId,
        @Pattern(regexp = "\\d{4,6}", message = "must be 4 to 6 digits")
        @Schema(description = "Son code PIN ; pour un caissier seulement.", nullable = true) String approverPin
) {
    /** A cancellation by a manager or an administrator, who needs no one else. */
    public CancelSaleRequest(String reason) {
        this(reason, null, null);
    }
}
