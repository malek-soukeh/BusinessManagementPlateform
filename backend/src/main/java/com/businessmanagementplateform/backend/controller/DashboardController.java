package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.dto.DashboardStatsResponse;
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
    private final CurrentUser currentUser;

    @GetMapping("/stats")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','EMPLOYEE')")
    public DashboardStatsResponse stats() {
        return dashboardService.getStats(currentUser.ownerFilter());
    }

}