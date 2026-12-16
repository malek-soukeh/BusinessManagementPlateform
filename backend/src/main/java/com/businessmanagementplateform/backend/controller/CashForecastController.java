package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.dto.CashForecastResponse;
import com.businessmanagementplateform.backend.service.CashForecastService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class CashForecastController {

    private final CashForecastService cashForecastService;

    @GetMapping("/cash-forecast")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Prévision de trésorerie",
            description = "Encaissements attendus des factures impayées, semaine par semaine (4 à 26 semaines, 13 par défaut). "
                    + "La date prévue d'une facture est son échéance plus le retard habituel de son client.")
    public CashForecastResponse forecast(@RequestParam(required = false) Integer weeks) {
        return cashForecastService.forecast(weeks);
    }
}
