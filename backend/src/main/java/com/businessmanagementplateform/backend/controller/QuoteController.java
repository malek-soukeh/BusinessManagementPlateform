package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.dto.ExtendQuoteRequest;
import com.businessmanagementplateform.backend.document.QuotePdfService;
import com.businessmanagementplateform.backend.document.QuotePdfService.QuotePdf;
import com.businessmanagementplateform.backend.dto.CreateQuoteRequest;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.dto.QuoteResponse;
import com.businessmanagementplateform.backend.dto.QuoteSummaryResponse;
import com.businessmanagementplateform.backend.dto.UpdateQuoteStatusRequest;
import com.businessmanagementplateform.backend.enums.QuoteStatus;
import com.businessmanagementplateform.backend.security.CurrentUser;
import com.businessmanagementplateform.backend.service.QuoteService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Quotes: every role makes them; an employee only sees and handles his own. */
@RestController
@RequestMapping("/api/quotes")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','EMPLOYEE')")
public class QuoteController {

    private final QuoteService quoteService;
    private final QuotePdfService quotePdfService;
    private final CurrentUser currentUser;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un devis", description = "Le devis est créé en brouillon, aux prix de vente actuels.")
    public QuoteResponse create(@Valid @RequestBody CreateQuoteRequest request) {
        return quoteService.create(request, currentUser.email());
    }

    @GetMapping
    public PageResponse<QuoteSummaryResponse> findAll(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) QuoteStatus status,
            @RequestParam(required = false) Long customerId,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return quoteService.findAll(q, status, customerId, currentUser.ownerFilter(), pageable);
    }

    @GetMapping("/{id}")
    public QuoteResponse findById(@PathVariable Long id) {
        return quoteService.findById(id, currentUser.ownerFilter());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un devis", description = "Seul un brouillon peut être modifié.")
    public QuoteResponse update(@PathVariable Long id, @Valid @RequestBody CreateQuoteRequest request) {
        return quoteService.update(id, request, currentUser.ownerFilter());
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Changer le statut d'un devis",
            description = "Brouillon → envoyé ; envoyé → accepté ou refusé. Un devis expiré ne peut plus être envoyé ni accepté.")
    public QuoteResponse changeStatus(@PathVariable Long id, @Valid @RequestBody UpdateQuoteStatusRequest request) {
        return quoteService.changeStatus(id, request.status(), currentUser.ownerFilter());
    }

    @PostMapping("/{id}/extend")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','EMPLOYEE')")
    @Operation(summary = "Prolonger un devis", description = "Un devis expiré redevient envoyé, aux mêmes prix.")
    public QuoteResponse extend(@PathVariable Long id, @Valid @RequestBody ExtendQuoteRequest request) {
        return quoteService.extend(id, request.validUntil(), currentUser.ownerFilter());
    }

    @PostMapping("/{id}/convert")
    @Operation(summary = "Transformer un devis en commande",
            description = "Crée une commande en attente avec les mêmes lignes et les mêmes prix que le devis.")
    public QuoteResponse convert(@PathVariable Long id) {
        return quoteService.convert(id, currentUser.ownerFilter());
    }

    @GetMapping("/{id}/pdf")
    @Operation(summary = "Télécharger le devis en PDF")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id) {
        QuotePdf pdf = quotePdfService.render(id, currentUser.ownerFilter());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(pdf.fileName()).build().toString())
                .body(pdf.content());
    }
}
