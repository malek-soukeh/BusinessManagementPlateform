package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.document.PurchaseOrderPdfService;
import com.businessmanagementplateform.backend.document.PurchaseOrderPdfService.PurchaseOrderPdf;
import com.businessmanagementplateform.backend.dto.CreatePurchaseOrderRequest;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.dto.PurchaseOrderResponse;
import com.businessmanagementplateform.backend.dto.PurchaseOrderSummaryResponse;
import com.businessmanagementplateform.backend.dto.ReceivePurchaseRequest;
import com.businessmanagementplateform.backend.dto.UpdatePurchaseStatusRequest;
import com.businessmanagementplateform.backend.enums.PurchaseOrderStatus;
import com.businessmanagementplateform.backend.security.CurrentUser;
import com.businessmanagementplateform.backend.service.PurchaseOrderService;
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

/** Purchase orders to the suppliers and their receptions: administrators and managers. */
@RestController
@RequestMapping("/api/purchase-orders")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class PurchaseOrderController {

    private final PurchaseOrderService purchaseOrderService;
    private final PurchaseOrderPdfService purchaseOrderPdfService;
    private final CurrentUser currentUser;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un bon de commande", description = "Créé en brouillon, aux coûts convenus avec le fournisseur.")
    public PurchaseOrderResponse create(@Valid @RequestBody CreatePurchaseOrderRequest request) {
        return purchaseOrderService.create(request, currentUser.email());
    }

    @GetMapping
    public PageResponse<PurchaseOrderSummaryResponse> findAll(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) PurchaseOrderStatus status,
            @RequestParam(required = false) Long supplierId,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return purchaseOrderService.findAll(q, status, supplierId, pageable);
    }

    @GetMapping("/{id}")
    public PurchaseOrderResponse findById(@PathVariable Long id) {
        return purchaseOrderService.findById(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un bon de commande", description = "Seul un brouillon peut être modifié.")
    public PurchaseOrderResponse update(@PathVariable Long id, @Valid @RequestBody CreatePurchaseOrderRequest request) {
        return purchaseOrderService.update(id, request);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Changer le statut d'un bon de commande",
            description = "Brouillon → envoyé ou annulé ; envoyé → annulé tant que rien n'est reçu ; reçu en partie → soldé.")
    public PurchaseOrderResponse changeStatus(@PathVariable Long id, @Valid @RequestBody UpdatePurchaseStatusRequest request) {
        return purchaseOrderService.changeStatus(id, request.status());
    }

    @PostMapping("/{id}/receptions")
    @Operation(summary = "Réceptionner des marchandises",
            description = "Le stock monte et le prix d'achat devient le coût moyen pondéré.")
    public PurchaseOrderResponse receive(@PathVariable Long id, @Valid @RequestBody ReceivePurchaseRequest request) {
        return purchaseOrderService.receive(id, request, currentUser.email());
    }

    @GetMapping("/{id}/pdf")
    @Operation(summary = "Télécharger le bon de commande en PDF")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id) {
        PurchaseOrderPdf pdf = purchaseOrderPdfService.render(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(pdf.fileName()).build().toString())
                .body(pdf.content());
    }
}
