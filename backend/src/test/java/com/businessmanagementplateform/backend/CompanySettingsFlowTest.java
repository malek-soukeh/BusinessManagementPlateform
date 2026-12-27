package com.businessmanagementplateform.backend;

import com.businessmanagementplateform.backend.document.CompanySource;
import com.businessmanagementplateform.backend.dto.CompanySettingsRequest;
import com.businessmanagementplateform.backend.dto.CompanySettingsResponse;
import com.businessmanagementplateform.backend.entity.CompanySettings;
import com.businessmanagementplateform.backend.repository.CompanySettingsRepository;
import com.businessmanagementplateform.backend.service.CompanySettingsService;
import com.businessmanagementplateform.backend.service.SaleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/** The company settings against the real database (V29). Rolled back. */
@SpringBootTest
@Transactional
class CompanySettingsFlowTest {

    @Autowired
    private CompanySettingsService settings;
    @Autowired
    private CompanySettingsRepository repository;
    @Autowired
    private CompanySource companySource;
    @Autowired
    private SaleService sales;

    @Test
    void theRowIsWrittenAtTheFirstStartAndOnlyOnce() {
        assertThat(repository.existsById(CompanySettings.ID)).isTrue();

        settings.initialize();

        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void aChangeShowsOnTheNextDocumentAndReceiptWithoutARestart() {
        CompanySettingsResponse saved = settings.update(new CompanySettingsRequest("Info Plus SARL", "Route de Gabès, Sfax",
                "7654321/B/M/000", "+216 74 000 000", "contact@infoplus.tn", "10 123 4567890123456 78"));

        assertThat(saved.updatedAt()).isNotNull();
        assertThat(companySource.current().name()).isEqualTo("Info Plus SARL");
        assertThat(companySource.current().bankAccount()).isEqualTo("10 123 4567890123456 78");
        assertThat(sales.settings().companyName()).isEqualTo("Info Plus SARL");
        assertThat(sales.settings().companyTaxNumber()).isEqualTo("7654321/B/M/000");
        assertThat(settings.get().address()).isEqualTo("Route de Gabès, Sfax");
    }
}
