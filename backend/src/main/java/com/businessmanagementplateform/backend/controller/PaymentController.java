package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.dto.CancelPaymentRequest;
import io.swagger.v3.oas.annotations.Operation;
import com.businessmanagementplateform.backend.dto.CreatePaymentRequest;
import com.businessmanagementplateform.backend.dto.PaymentResponse;
import com.businessmanagementplateform.backend.service.PaymentService;
import jakarta.validation.Valid;
import com.businessmanagementplateform.backend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/invoices/{invoiceId}/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final CurrentUser currentUser;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public PaymentResponse record(@PathVariable Long invoiceId,
                                  @Valid @RequestBody CreatePaymentRequest request,
                                  Authentication authentication) {
        return paymentService.record(invoiceId, request, authentication.getName());
    }

    @PostMapping("/{paymentId}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Annuler un paiement saisi par erreur",
            description = "Le paiement est conservé avec son motif mais ne compte plus ; la facture redevient à payer.")
    public PaymentResponse cancel(@PathVariable Long invoiceId, @PathVariable Long paymentId,
                                  @Valid @RequestBody CancelPaymentRequest request) {
        return paymentService.cancel(invoiceId, paymentId, request.reason(), currentUser.email());
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','EMPLOYEE')")
    public List<PaymentResponse> findByInvoice(@PathVariable Long invoiceId) {
        return paymentService.findByInvoice(invoiceId, currentUser.ownerFilter());
    }

}