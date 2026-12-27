package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.dto.CompanySettingsRequest;
import com.businessmanagementplateform.backend.dto.CompanySettingsResponse;
import com.businessmanagementplateform.backend.service.CompanySettingsService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The seller printed on the documents: administrators only. */
@RestController
@RequestMapping("/api/company-settings")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class CompanySettingsController {

    private final CompanySettingsService companySettingsService;

    @GetMapping
    public CompanySettingsResponse get() {
        return companySettingsService.get();
    }

    @PutMapping
    @Operation(summary = "Modifier les paramètres de l'entreprise",
            description = "Pris en compte dès le document suivant (factures, devis, avoirs, bons de commande, reçus, e-mails).")
    public CompanySettingsResponse update(@Valid @RequestBody CompanySettingsRequest request) {
        return companySettingsService.update(request);
    }
}
