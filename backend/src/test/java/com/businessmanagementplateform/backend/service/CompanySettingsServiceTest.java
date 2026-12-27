package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.document.CompanyProperties;
import com.businessmanagementplateform.backend.dto.CompanySettingsRequest;
import com.businessmanagementplateform.backend.dto.CompanySettingsResponse;
import com.businessmanagementplateform.backend.entity.CompanySettings;
import com.businessmanagementplateform.backend.repository.CompanySettingsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompanySettingsServiceTest {

    /** What the COMPANY_* variables give, with the blanks of an unfilled .env. */
    private static final CompanyProperties VARIABLES = new CompanyProperties(" TechDistrib SARL ",
            "12 rue de Marseille, Tunis", "1234567/A/M/000", "", null, "08 006 0123456789012 34");

    @Mock
    private CompanySettingsRepository repository;

    private CompanySettingsService service;

    @BeforeEach
    void setUp() {
        service = new CompanySettingsService(repository, VARIABLES);
    }

    private static CompanySettings saved(String name, String bankAccount) {
        CompanySettings settings = new CompanySettings();
        settings.setName(name);
        settings.setBankAccount(bankAccount);
        return settings;
    }

    @Test
    void theFirstStartCopiesTheVariablesWithoutTheBlanks() {
        when(repository.existsById(CompanySettings.ID)).thenReturn(false);

        service.initialize();

        ArgumentCaptor<CompanySettings> row = ArgumentCaptor.forClass(CompanySettings.class);
        verify(repository).save(row.capture());
        assertThat(row.getValue().getId()).isEqualTo(CompanySettings.ID);
        assertThat(row.getValue().getName()).isEqualTo("TechDistrib SARL");
        assertThat(row.getValue().getTaxNumber()).isEqualTo("1234567/A/M/000");
        assertThat(row.getValue().getPhone()).isNull();
        assertThat(row.getValue().getEmail()).isNull();
    }

    @Test
    void theNextStartsKeepWhatTheScreenSaved() {
        when(repository.existsById(CompanySettings.ID)).thenReturn(true);

        service.initialize();

        verify(repository, never()).save(any());
    }

    @Test
    void theDocumentsReadTheSavedRowAndNoLongerTheVariables() {
        when(repository.findById(CompanySettings.ID)).thenReturn(Optional.of(saved("Info Plus", null)));

        CompanyProperties company = service.current();

        assertThat(company.name()).isEqualTo("Info Plus");
        assertThat(company.bankAccount()).isNull();
        assertThat(company.taxNumber()).isNull();
    }

    @Test
    void theVariablesStandInWhileThereIsNoRowYet() {
        when(repository.findById(CompanySettings.ID)).thenReturn(Optional.empty());

        assertThat(service.current()).isSameAs(VARIABLES);
        CompanySettingsResponse shown = service.get();
        assertThat(shown.name()).isEqualTo("TechDistrib SARL");
        assertThat(shown.phone()).isNull();
        assertThat(shown.updatedAt()).isNull();
    }

    @Test
    void anUpdateTrimsTheValuesAndEmptiesTheBlankOnes() {
        when(repository.findById(CompanySettings.ID)).thenReturn(Optional.of(saved("TechDistrib", "08 123")));
        when(repository.saveAndFlush(any(CompanySettings.class))).thenAnswer(call -> call.getArgument(0));

        CompanySettingsResponse response = service.update(new CompanySettingsRequest("  Info Plus  ", "Sfax",
                " 7654321/B ", "  ", "contact@infoplus.tn", ""));

        assertThat(response.name()).isEqualTo("Info Plus");
        assertThat(response.taxNumber()).isEqualTo("7654321/B");
        assertThat(response.phone()).isNull();
        assertThat(response.bankAccount()).isNull();
        assertThat(response.email()).isEqualTo("contact@infoplus.tn");
    }

    @Test
    void anUpdateBeforeTheFirstRowCreatesIt() {
        when(repository.findById(CompanySettings.ID)).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any(CompanySettings.class))).thenAnswer(call -> call.getArgument(0));

        service.update(new CompanySettingsRequest("Info Plus", null, null, null, null, null));

        ArgumentCaptor<CompanySettings> row = ArgumentCaptor.forClass(CompanySettings.class);
        verify(repository).saveAndFlush(row.capture());
        assertThat(row.getValue().getId()).isEqualTo(CompanySettings.ID);
        assertThat(row.getValue().getName()).isEqualTo("Info Plus");
    }
}
