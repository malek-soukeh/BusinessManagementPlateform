package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST and PUT /api/suppliers. */
public record SupplierRequest(
        @NotBlank @Size(max = 150) @Schema(example = "Huilerie du Sahel") String name,
        @Size(max = 150) String contactName,
        @Email @Size(max = 255) String email,
        @Size(max = 20) String phone,
        @Size(max = 255) String address,
        @Size(max = 50) @Schema(description = "Matricule fiscal, unique s'il est renseigné.") String taxNumber,
        @Size(max = 1000) String notes
) {
}
