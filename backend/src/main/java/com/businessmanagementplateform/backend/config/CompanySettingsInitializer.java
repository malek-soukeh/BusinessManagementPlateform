package com.businessmanagementplateform.backend.config;

import com.businessmanagementplateform.backend.service.CompanySettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/** At the first start, copies the COMPANY_* variables into the company settings (D52). */
@Component
@RequiredArgsConstructor
public class CompanySettingsInitializer implements CommandLineRunner {

    private final CompanySettingsService companySettingsService;

    @Override
    public void run(String... args) {
        companySettingsService.initialize();
    }
}
