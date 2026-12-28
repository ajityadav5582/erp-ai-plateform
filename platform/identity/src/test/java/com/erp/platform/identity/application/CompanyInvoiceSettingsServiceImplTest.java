package com.erp.platform.identity.application;

import com.erp.platform.identity.application.dto.CompanyInvoiceSettingsResponse;
import com.erp.platform.identity.application.dto.UpdateCompanyInvoiceSettingsRequest;
import com.erp.platform.identity.application.dto.UpdateStampSignatureRequest;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyInvoiceSettings;
import com.erp.platform.identity.infrastructure.persistence.CompanyInvoiceSettingsRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.security.authentication.AuthenticatedUser;
import com.erp.platform.security.web.SecurityExceptionHandler;
import com.erp.platform.identity.interfaces.rest.CompanyInvoiceSettingsController;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CompanyInvoiceSettingsServiceImplTest {

    private static Validator validator;

    @Mock
    private CompanyInvoiceSettingsRepository settingsRepository;

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private CurrentTenantProvider currentTenantProvider;

    @Mock
    private AuthorizationService authorizationService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private CompanyInvoiceSettingsServiceImpl service;

    @BeforeAll
    static void initValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @BeforeEach
    void setUp() {
        service = new CompanyInvoiceSettingsServiceImpl(
                settingsRepository, companyRepository, currentTenantProvider, authorizationService, jdbcTemplate);
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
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

    @Test
    @DisplayName("resolveFormat enforces SCHEDULE_5 for buyer PAN or Credit/Debit Notes even when default is SCHEDULE_5KHA")
    void resolveFormatEnforcesIrdScheduleOverrides() {
        CompanyInvoiceSettings settings = CompanyInvoiceSettings.create(1L, 10L);
        settings.setDefaultFormat(CompanyInvoiceSettings.InvoiceFormat.SCHEDULE_5KHA);

        // Unregistered buyer -> returns company default SCHEDULE_5KHA
        assertThat(service.resolveFormat(settings, null, "TAX_INVOICE", new BigDecimal("15000.00")))
                .isEqualTo("SCHEDULE_5KHA");
        assertThat(service.resolveFormat(settings, "  ", "TAX_INVOICE", new BigDecimal("5000.00")))
                .isEqualTo("SCHEDULE_5KHA");

        // Registered B2B buyer with PAN -> always forced to SCHEDULE_5
        assertThat(service.resolveFormat(settings, "601234567", "TAX_INVOICE", new BigDecimal("15000.00")))
                .isEqualTo("SCHEDULE_5");

        // Credit / Debit Notes -> always forced to SCHEDULE_5 regardless of buyer PAN or company default
        assertThat(service.resolveFormat(settings, null, "CREDIT_NOTE", new BigDecimal("2000.00")))
                .isEqualTo("SCHEDULE_5");
        assertThat(service.resolveFormat(settings, null, "DEBIT_NOTE", new BigDecimal("2000.00")))
                .isEqualTo("SCHEDULE_5");
    }

    @Test
    @DisplayName("Non-admin user is rejected with 403 AccessDeniedException when updating or deleting stamp/signature")
    void nonAdminCannotModifyOrDeleteStampSignature() throws Exception {
        when(authorizationService.isAnyAdmin()).thenReturn(false);

        UpdateStampSignatureRequest request = new UpdateStampSignatureRequest(
                "data:image/png;base64,iVBORw0KGgo=", null, false, false,
                "MEDIUM", true, false, false);

        assertThatThrownBy(() -> service.updateStampSignature(1L, 10L, request))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.deleteStampSignature(1L, 10L, "ALL"))
                .isInstanceOf(AccessDeniedException.class);

        verify(settingsRepository, never()).save(any());

        when(currentTenantProvider.getCurrentTenantId()).thenReturn(1L);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                        new CompanyInvoiceSettingsController(service, companyRepository, currentTenantProvider))
                .setControllerAdvice(new SecurityExceptionHandler())
                .build();

        ObjectMapper mapper = new ObjectMapper();
        mockMvc.perform(put("/api/v1/identity/company-invoice-settings/stamp-signature?companyId=10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/identity/company-invoice-settings/stamp-signature?companyId=10&target=ALL"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Admin update persists stamp/signature size, placement flags, audit timestamp, actor ID, and audit log")
    void adminUpdatePersistsStampSignatureAndAuditMetadata() {
        when(authorizationService.isAnyAdmin()).thenReturn(true);

        AuthenticatedUser principal = mock(AuthenticatedUser.class);
        when(principal.getUserId()).thenReturn("77");
        when(principal.getEmail()).thenReturn("admin@company.np");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Collections.emptyList()));

        Company company = mock(Company.class);
        when(company.getTenantId()).thenReturn(1L);
        when(companyRepository.findById(10L)).thenReturn(Optional.of(company));

        CompanyInvoiceSettings existing = CompanyInvoiceSettings.create(1L, 10L);
        when(settingsRepository.findByTenantIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(existing));
        when(settingsRepository.save(any(CompanyInvoiceSettings.class))).thenAnswer(inv -> inv.getArgument(0));

        String pngDataUrl = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";
        UpdateStampSignatureRequest request = new UpdateStampSignatureRequest(
                pngDataUrl,
                pngDataUrl,
                false,
                false,
                "LARGE",
                true,
                true,
                false
        );

        CompanyInvoiceSettingsResponse response = service.updateStampSignature(1L, 10L, request);

        assertThat(response.stampImageUrl()).isEqualTo(pngDataUrl);
        assertThat(response.signatureImageUrl()).isEqualTo(pngDataUrl);
        assertThat(response.stampSignatureSize()).isEqualTo("LARGE");
        assertThat(response.stampOnInvoices()).isTrue();
        assertThat(response.stampOnReceipts()).isTrue();
        assertThat(response.stampOnNotes()).isFalse();
        assertThat(response.stampUpdatedBy()).isEqualTo(77L);
        assertThat(response.stampUpdatedAt()).isNotNull();

        verify(jdbcTemplate).update(
                contains("INSERT INTO fiscal_audit_logs"),
                eq(1L),
                eq(10L),
                eq("STAMP_SIGNATURE_UPDATED"),
                eq("10"),
                eq(77L),
                eq("admin@company.np"),
                anyString()
        );
    }
}
