package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.document.CompanyProperties;
import com.businessmanagementplateform.backend.document.CompanySource;
import com.businessmanagementplateform.backend.dto.CompanySettingsRequest;
import com.businessmanagementplateform.backend.dto.CompanySettingsResponse;
import com.businessmanagementplateform.backend.entity.CompanySettings;
import com.businessmanagementplateform.backend.repository.CompanySettingsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The company settings (D52). The COMPANY_* variables only fill the row at the first start
 * ({@link #initialize()}); afterwards the screen is the only source.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CompanySettingsService implements CompanySource {

    private final CompanySettingsRepository repository;
    private final CompanyProperties firstStart;

    /** Writes the row from the variables if there is none yet; does nothing otherwise. */
    @Transactional
    public void initialize() {
        if (repository.existsById(CompanySettings.ID)) {
            return;
        }
        CompanySettings settings = new CompanySettings();
        settings.setName(clean(firstStart.name()));
        settings.setAddress(clean(firstStart.address()));
        settings.setTaxNumber(clean(firstStart.taxNumber()));
        settings.setPhone(clean(firstStart.phone()));
        settings.setEmail(clean(firstStart.email()));
        settings.setBankAccount(clean(firstStart.bankAccount()));
        repository.save(settings);
        log.info("Company settings created from the COMPANY_* variables");
    }

    /** The seller of the documents; the variables while the row does not exist yet. */
    @Override
    @Transactional(readOnly = true)
    public CompanyProperties current() {
        return repository.findById(CompanySettings.ID)
                .map(settings -> new CompanyProperties(settings.getName(), settings.getAddress(),
                        settings.getTaxNumber(), settings.getPhone(), settings.getEmail(), settings.getBankAccount()))
                .orElse(firstStart);
    }

    @Transactional(readOnly = true)
    public CompanySettingsResponse get() {
        return repository.findById(CompanySettings.ID)
                .map(CompanySettingsService::toResponse)
                .orElseGet(() -> new CompanySettingsResponse(clean(firstStart.name()), clean(firstStart.address()),
                        clean(firstStart.taxNumber()), clean(firstStart.phone()), clean(firstStart.email()),
                        clean(firstStart.bankAccount()), null));
    }

    @Transactional
    public CompanySettingsResponse update(CompanySettingsRequest request) {
        CompanySettings settings = repository.findById(CompanySettings.ID).orElseGet(CompanySettings::new);
        settings.setName(clean(request.name()));
        settings.setAddress(clean(request.address()));
        settings.setTaxNumber(clean(request.taxNumber()));
        settings.setPhone(clean(request.phone()));
        settings.setEmail(clean(request.email()));
        settings.setBankAccount(clean(request.bankAccount()));
        return toResponse(repository.saveAndFlush(settings));
    }

    private static CompanySettingsResponse toResponse(CompanySettings settings) {
        return new CompanySettingsResponse(settings.getName(), settings.getAddress(), settings.getTaxNumber(),
                settings.getPhone(), settings.getEmail(), settings.getBankAccount(), settings.getUpdatedAt());
    }

    private static String clean(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
