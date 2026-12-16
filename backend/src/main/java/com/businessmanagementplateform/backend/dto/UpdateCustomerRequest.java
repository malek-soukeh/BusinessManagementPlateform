package com.businessmanagementplateform.backend.dto;

import com.businessmanagementplateform.backend.enums.CustomerStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;

public record UpdateCustomerRequest(
        @NotBlank @Size(max = 100)
        String firstName,

        @NotBlank @Size(max = 100)
        String lastName,

        @NotBlank @Email @Size(max = 255)
        String email,

        @Size(max = 20)
        String phone,

        @Size(max = 255)
        String address,

        @Size(max = 150)
        String company,

        @Size(max = 50)
        String taxNumber,

        CustomerStatus status,

        @DecimalMin("0") @Digits(integer = 11, fraction = 3)
        @Schema(description = "Plafond d'encours (factures impayées) ; vide : pas de plafond. Réservé à ADMIN et MANAGER.",
                example = "5000.000")
        BigDecimal creditLimit
) {
}