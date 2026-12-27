package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.dto.CancelSaleRequest;
import com.businessmanagementplateform.backend.dto.CreateSaleRequest;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.dto.SaleCategoryResponse;
import com.businessmanagementplateform.backend.dto.SaleCustomerResponse;
import com.businessmanagementplateform.backend.dto.SaleResponse;
import com.businessmanagementplateform.backend.dto.SaleSettingsResponse;
import com.businessmanagementplateform.backend.dto.SaleApproverResponse;
import com.businessmanagementplateform.backend.dto.DaySalesResponse;
import com.businessmanagementplateform.backend.security.CurrentUser;
import com.businessmanagementplateform.backend.service.SaleService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** The cash register: sales at the counter. */
@RestController
@RequestMapping("/api/sales")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','CASHIER')")
@RequiredArgsConstructor
public class SaleController {

    private final SaleService saleService;
    private final CurrentUser currentUser;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Vendre au comptoir",
            description = "En une seule opération : commande livrée, sortie de stock, facture et paiement. "
                    + "Si une étape est refusée, rien n'est enregistré.")
    public SaleResponse sell(@Valid @RequestBody CreateSaleRequest request) {
        return saleService.sell(request, currentUser.email());
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Annuler une vente",
            description = "Le stock est rendu, la facture annulée et le paiement marqué remboursé. Un caissier n'annule "
                    + "que ses ventes du jour, avec un responsable qui tape son code PIN (approverId, approverPin).")
    public SaleResponse cancel(@PathVariable Long id, @Valid @RequestBody CancelSaleRequest request) {
        return saleService.cancel(id, request, currentUser.email());
    }

    @GetMapping("/approvers")
    @Operation(summary = "Responsables pouvant accepter une annulation", description = "Ceux qui ont choisi un code PIN.")
    public List<SaleApproverResponse> approvers() {
        return saleService.approvers();
    }

    @GetMapping("/day")
    @Operation(summary = "Ventes du jour par caissier",
            description = "Un caissier ne voit que les siennes, du jour même ; un responsable choisit la date.")
    public DaySalesResponse day(@RequestParam(required = false) LocalDate date) {
        return saleService.day(date, currentUser.ownerFilter());
    }

    @GetMapping
    @Operation(summary = "Ventes au comptoir", description = "Un caissier ne voit que les siennes.")
    public PageResponse<SaleResponse> findAll(@PageableDefault(size = 20) Pageable pageable) {
        return saleService.findAll(currentUser.ownerFilter(), pageable);
    }

    @GetMapping("/customers")
    @Operation(summary = "Chercher un client pour une vente", description = "À partir de 2 caractères, sans coordonnées.")
    public List<SaleCustomerResponse> customers(@RequestParam String q) {
        return saleService.customers(q);
    }

    @GetMapping("/categories")
    @Operation(summary = "Catégories de la caisse", description = "Celles qui ont des produits actifs, par nom.")
    public List<SaleCategoryResponse> categories() {
        return saleService.categories();
    }

    @GetMapping("/settings")
    @Operation(summary = "Réglages de la caisse", description = "TVA, timbre et en-tête du ticket.")
    public SaleSettingsResponse settings() {
        return saleService.settings();
    }
}
