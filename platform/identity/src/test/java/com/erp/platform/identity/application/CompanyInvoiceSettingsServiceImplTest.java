package com.erp.platform.identity.application;

import com.erp.platform.identity.application.dto.CompanyInvoiceSettingsResponse;
import com.erp.platform.identity.application.dto.UpdateCompanyInvoiceSettingsRequest;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyInvoiceSettings;
import com.erp.platform.identity.infrastructure.persistence.CompanyInvoiceSettingsRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompanyInvoiceSettingsServiceImplTest {

    private static Validator validator;

    @Mock
    private CompanyInvoiceSettingsRepository settingsRepository;

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private CurrentTenantProvider currentTenantProvider;

    private CompanyInvoiceSettingsServiceImpl service;

    @BeforeAll
    static void initValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @BeforeEach
    void setUp() {
        service = new CompanyInvoiceSettingsServiceImpl(
                settingsRepository, companyRepository, currentTenantProvider);
    }

    @Test
    @DisplayName("getSettings creates safe paper size and autoPrintPos defaults when missing")
    void getSettingsCreatesSafeDefaults() {
        when(settingsRepository.findByTenantIdAndCompanyId(1L, 10L)).thenReturn(Optional.empty());
        when(settingsRepository.save(any(CompanyInvoiceSettings.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        CompanyInvoiceSettingsResponse response = service.getSettings(1L, 10L);

        assertThat(response.defaultFormat()).isEqualTo("SCHEDULE_5");
        assertThat(response.layoutTemplate()).isEqualTo("BANNER_SOLID");
        assertThat(response.defaultPaperSize()).isEqualTo("A4");
        assertThat(response.salesPaperSize()).isEqualTo("A4");
        assertThat(response.posPaperSize()).isEqualTo("THERMAL_80MM");
        assertThat(response.fuelPaperSize()).isEqualTo("THERMAL_80MM");
        assertThat(response.autoPrintPos()).isFalse();
    }

    @Test
    @DisplayName("upsertSettings persists paper sizes and autoPrintPos")
    void upsertSettingsPersistsPaperSizesAndAutoPrint() {
        Company company = mock(Company.class);
        when(company.getTenantId()).thenReturn(1L);
        when(companyRepository.findById(10L)).thenReturn(Optional.of(company));

        CompanyInvoiceSettings existing = CompanyInvoiceSettings.create(1L, 10L);
        when(settingsRepository.findByTenantIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(existing));
        when(settingsRepository.save(any(CompanyInvoiceSettings.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        UpdateCompanyInvoiceSettingsRequest request = new UpdateCompanyInvoiceSettingsRequest(
                "SCHEDULE_5KHA",
                "BANNER_GRADIENT",
                "#0F766E",
                null,
                "Thank you",
                true,
                true,
                new BigDecimal("15000.00"),
                "A5",
                "A5",
                "THERMAL_58MM",
                "THERMAL_80MM",
                true
        );

        CompanyInvoiceSettingsResponse response = service.upsertSettings(1L, 10L, request);

        assertThat(response.defaultFormat()).isEqualTo("SCHEDULE_5KHA");
        assertThat(response.layoutTemplate()).isEqualTo("BANNER_GRADIENT");
        assertThat(response.primaryColor()).isEqualTo("#0F766E");
        assertThat(response.defaultPaperSize()).isEqualTo("A5");
        assertThat(response.salesPaperSize()).isEqualTo("A5");
        assertThat(response.posPaperSize()).isEqualTo("THERMAL_58MM");
        assertThat(response.fuelPaperSize()).isEqualTo("THERMAL_80MM");
        assertThat(response.autoPrintPos()).isTrue();
    }

    @Test
    @DisplayName("UpdateCompanyInvoiceSettingsRequest rejects invalid paper size or layout template")
    void validationRejectsInvalidPaperSize() {
        UpdateCompanyInvoiceSettingsRequest invalid = new UpdateCompanyInvoiceSettingsRequest(
                "SCHEDULE_5",
                "INVALID_LAYOUT",
                "#1E40AF",
                null,
                null,
                true,
                true,
                BigDecimal.TEN,
                "LETTER",
                "A4",
                "THERMAL_80MM",
                "THERMAL_80MM",
                false
        );

        Set<ConstraintViolation<UpdateCompanyInvoiceSettingsRequest>> violations = validator.validate(invalid);
        assertThat(violations).hasSize(2);
    }
}
