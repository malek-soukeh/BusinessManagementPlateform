package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.dto.RefuseDeliveryRequest;
import com.businessmanagementplateform.backend.dto.CreateCreditNoteRequest;
import com.businessmanagementplateform.backend.dto.CreditNoteResponse;
import com.businessmanagementplateform.backend.dto.InvoiceResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.businessmanagementplateform.backend.dto.AssignDeliveryRequest;
import com.businessmanagementplateform.backend.dto.CompleteDeliveryRequest;
import com.businessmanagementplateform.backend.dto.CourierResponse;
import com.businessmanagementplateform.backend.dto.DeliveryResponse;
import com.businessmanagementplateform.backend.dto.FailDeliveryRequest;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.security.CurrentUser;
import com.businessmanagementplateform.backend.service.DeliveryService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DeliveryController {

    private final DeliveryService deliveryService;
    private final CurrentUser currentUser;

    @GetMapping("/orders/{orderId}/delivery")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','EMPLOYEE')")
    @Operation(summary = "Livraison d'une commande", description = "204 quand la commande n'a pas de livreur.")
    public ResponseEntity<DeliveryResponse> findByOrder(@PathVariable Long orderId) {
        return deliveryService.findByOrder(orderId, currentUser.ownerFilter())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping("/orders/{orderId}/delivery")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Affecter une commande à un livreur",
            description = "Commande confirmée ou expédiée ; un nouvel appel change le livreur, l'adresse ou la date.")
    public DeliveryResponse assign(@PathVariable Long orderId, @Valid @RequestBody AssignDeliveryRequest request) {
        return deliveryService.assign(orderId, request);
    }

    @GetMapping("/deliveries")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','COURIER')")
    @Operation(summary = "Livraisons à faire ou faites", description = "Un livreur ne voit que les siennes.")
    public PageResponse<DeliveryResponse> findAll(@RequestParam(defaultValue = "false") boolean delivered,
                                                  @PageableDefault(size = 20) Pageable pageable) {
        return deliveryService.findAll(delivered, currentUser.ownerFilter(), pageable);
    }

    @GetMapping("/deliveries/couriers")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Livreurs actifs")
    public List<CourierResponse> couriers() {
        return deliveryService.couriers();
    }

    @PostMapping("/deliveries/{id}/start")
    @PreAuthorize("hasRole('COURIER')")
    @Operation(summary = "Partir en livraison", description = "La commande passe à SHIPPED.")
    public DeliveryResponse start(@PathVariable Long id) {
        return deliveryService.start(id, currentUser.email());
    }

    @PostMapping("/orders/{orderId}/delivery-failure")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Signaler un échec de livraison à la place du livreur",
            description = "Pour une commande expédiée, avec ou sans livreur : elle revient à CONFIRMED.")
    public void failByManager(@PathVariable Long orderId, @Valid @RequestBody FailDeliveryRequest request) {
        deliveryService.failByManager(orderId, request);
    }

    @PostMapping("/deliveries/{id}/fail")
    @PreAuthorize("hasRole('COURIER')")
    @Operation(summary = "Signaler un échec de livraison",
            description = "La commande revient à CONFIRMED : elle peut être replanifiée, ou annulée.")
    public DeliveryResponse fail(@PathVariable Long id, @Valid @RequestBody FailDeliveryRequest request) {
        return deliveryService.fail(id, request, currentUser.email());
    }

    @PostMapping("/deliveries/{id}/complete")
    @PreAuthorize("hasRole('COURIER')")
    @Operation(summary = "Marquer livrée",
            description = "La commande passe à DELIVERED, avec le nom du réceptionnaire ; la facture est encaissée en totalité.")
    public DeliveryResponse complete(@PathVariable Long id, @Valid @RequestBody CompleteDeliveryRequest request) {
        return deliveryService.complete(id, request.recipientName(), request.paidWith(), currentUser.email());
    }

    @PostMapping("/deliveries/{id}/refusal")
    @PreAuthorize("hasRole('COURIER')")
    @Operation(summary = "Refus partiel à la livraison",
            description = "Le client garde le reste : la commande et son total baissent, les articles refusés reviennent en stock.")
    public DeliveryResponse refuse(@PathVariable Long id, @Valid @RequestBody RefuseDeliveryRequest request) {
        return deliveryService.refuse(id, request, currentUser.email());
    }

    @GetMapping("/deliveries/{id}/invoice")
    @PreAuthorize("hasRole('COURIER')")
    @Operation(summary = "Facture d'une livraison faite", description = "Pour enregistrer un retour du client.")
    public InvoiceResponse invoice(@PathVariable Long id) {
        return deliveryService.invoice(id, currentUser.email());
    }

    @PostMapping("/deliveries/{id}/credit-notes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('COURIER')")
    @Operation(summary = "Retour client reçu par le livreur", description = "Crée l'avoir, comme sur la facture.")
    public CreditNoteResponse recordReturn(@PathVariable Long id, @Valid @RequestBody CreateCreditNoteRequest request) {
        return deliveryService.recordReturn(id, request, currentUser.email());
    }
}
