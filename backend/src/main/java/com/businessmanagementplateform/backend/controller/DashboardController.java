package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.dto.DashboardStatsResponse;
import com.businessmanagementplateform.backend.dto.TodoItemResponse;
import com.businessmanagementplateform.backend.service.TodoService;
import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import com.businessmanagementplateform.backend.service.DashboardService;
import com.businessmanagementplateform.backend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;
    private final TodoService todoService;
    private final CurrentUser currentUser;

    @GetMapping("/stats")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','EMPLOYEE')")
    public DashboardStatsResponse stats() {
        return dashboardService.getStats(currentUser.ownerFilter());
    }

    @GetMapping("/todo")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','EMPLOYEE')")
    @Operation(summary = "À faire", description = "Ce qui attend quelqu'un, le plus pressé d'abord ; un employé ne voit "
            + "que ses commandes, factures et devis, sans les livraisons, les achats ni les encaissements des livreurs.")
    public List<TodoItemResponse> todo() {
        return todoService.todo(currentUser.ownerFilter());
    }

}