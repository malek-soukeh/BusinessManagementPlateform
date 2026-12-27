package com.businessmanagementplateform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of PUT /api/company-settings. Only the name is required; an empty value is left out of the documents. */
public record CompanySettingsRequest(
        @NotBlank @Size(max = 150) @Schema(example = "TechDistrib SARL") String name,
        @Size(max = 255) String address,
        @Size(max = 50) @Schema(description = "Matricule fiscal.", example = "1234567/A/M/000") String taxNumber,
        @Size(max = 20) String phone,
        @Email @Size(max = 255) String email,
        @Size(max = 50) @Schema(description = "RIB, imprimé au bas des factures et des devis.") String bankAccount
) {
}
