package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.document.CreditNotePdfService;
import com.businessmanagementplateform.backend.document.InvoicePdfService.InvoicePdf;
import com.businessmanagementplateform.backend.dto.CreateCreditNoteRequest;
import com.businessmanagementplateform.backend.dto.CreditNoteResponse;
import com.businessmanagementplateform.backend.security.CurrentUser;
import com.businessmanagementplateform.backend.service.CreditNoteService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/invoices/{invoiceId}/credit-notes")
@RequiredArgsConstructor
public class CreditNoteController {

    private final CreditNoteService creditNoteService;
    private final CreditNotePdfService creditNotePdfService;
    private final CurrentUser currentUser;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Enregistrer un retour et créer l'avoir",
            description = "Commande livrée seulement. L'avoir diminue ce que le client doit ; ce qu'il a payé en trop est remboursé.")
    public CreditNoteResponse create(@PathVariable Long invoiceId, @Valid @RequestBody CreateCreditNoteRequest request) {
        return creditNoteService.create(invoiceId, request, currentUser.email());
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','EMPLOYEE')")
    @Operation(summary = "Avoirs d'une facture")
    public List<CreditNoteResponse> findByInvoice(@PathVariable Long invoiceId) {
        return creditNoteService.findByInvoice(invoiceId, currentUser.ownerFilter());
    }

    @GetMapping("/{id}/pdf")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','EMPLOYEE')")
    @Operation(summary = "Télécharger l'avoir en PDF")
    public ResponseEntity<byte[]> pdf(@PathVariable Long invoiceId, @PathVariable Long id) {
        InvoicePdf pdf = creditNotePdfService.render(invoiceId, id, currentUser.ownerFilter());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(pdf.fileName()).build().toString())
                .body(pdf.content());
    }
}
