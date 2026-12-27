package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.dto.CashHandoverResponse;
import com.businessmanagementplateform.backend.dto.CourierCashResponse;
import com.businessmanagementplateform.backend.dto.HandOverRequest;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.security.CurrentUser;
import com.businessmanagementplateform.backend.service.CourierCashService;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/couriers")
@RequiredArgsConstructor
public class CourierCashController {

    private final CourierCashService courierCashService;
    private final CurrentUser currentUser;

    @GetMapping("/cash")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Encaissements à remettre", description = "Par livreur : espèces et chèques pas encore remis.")
    public List<CourierCashResponse> pending() {
        return courierCashService.pending();
    }

    @GetMapping("/me/cash")
    @PreAuthorize("hasRole('COURIER')")
    @Operation(summary = "Ce que le livreur connecté doit remettre")
    public CourierCashResponse mine() {
        return courierCashService.mine(currentUser.email());
    }

    @PostMapping("/{courierId}/handovers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Recevoir la remise d'un livreur",
            description = "Tout ce qu'il détient est marqué remis, avec les espèces comptées ; un écart demande une note.")
    public CashHandoverResponse handOver(@PathVariable Long courierId, @Valid @RequestBody HandOverRequest request) {
        return courierCashService.handOver(courierId, request, currentUser.email());
    }

    @GetMapping("/handovers")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Remises reçues", description = "Les plus récentes d'abord.")
    public PageResponse<CashHandoverResponse> history(@PageableDefault(size = 20) Pageable pageable) {
        return courierCashService.history(pageable);
    }
}
