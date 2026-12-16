package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.dto.ReminderHistoryResponse;
import com.businessmanagementplateform.backend.dto.ReminderResponse;
import com.businessmanagementplateform.backend.security.CurrentUser;
import com.businessmanagementplateform.backend.service.PaymentReminderService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/invoices/{invoiceId}/reminders")
@RequiredArgsConstructor
public class ReminderController {

    private final PaymentReminderService reminderService;
    private final CurrentUser currentUser;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','EMPLOYEE')")
    @Operation(summary = "Relances d'une facture",
            description = "Historique des relances et niveau de la prochaine ; un employé ne voit que les factures de ses commandes.")
    public ReminderHistoryResponse history(@PathVariable Long invoiceId) {
        return reminderService.history(invoiceId, currentUser.ownerFilter());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Relancer le client maintenant",
            description = "Envoie au client, par e-mail avec la facture en PDF, la relance du niveau suivant. "
                    + "Un échec du serveur d'e-mail est gardé dans l'historique (statut FAILED).")
    public ReminderResponse send(@PathVariable Long invoiceId) {
        return reminderService.sendNow(invoiceId, currentUser.email());
    }
}
