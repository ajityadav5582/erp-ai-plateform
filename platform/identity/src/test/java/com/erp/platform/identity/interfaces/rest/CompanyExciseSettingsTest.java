package com.erp.platform.identity.interfaces.rest;

import com.erp.platform.identity.application.AuthorizationService;
import com.erp.platform.identity.application.CompanyService;
import com.erp.platform.identity.application.CurrentTenantProvider;
import com.erp.platform.identity.application.dto.CompanyResponse;
import com.erp.platform.identity.application.dto.UpdateCompanyRequest;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CompanyExciseSettingsTest {

    private CompanyRepository companyRepository;
    private CompanyController controller;
    private Company company;

    @BeforeEach
    void setUp() {
        companyRepository = mock(CompanyRepository.class);
        CompanyService companyService = mock(CompanyService.class);
        CurrentTenantProvider tenantProvider = mock(CurrentTenantProvider.class);
        AuthorizationService authorizationService = mock(AuthorizationService.class);
        when(tenantProvider.getCurrentTenantId()).thenReturn(1L);
        when(authorizationService.isAnyAdmin()).thenReturn(true);

        company = Company.create(1L, "C1", "Distillery Co");
        ReflectionTestUtils.setField(company, "id", 10L);

        when(companyRepository.findById(10L)).thenReturn(Optional.of(company));
        when(companyRepository.save(any(Company.class))).thenAnswer(inv -> inv.getArgument(0));

        controller = new CompanyController(companyRepository, companyService, tenantProvider);
        ReflectionTestUtils.setField(controller, "authorizationService", authorizationService);
    }

    @Test
    @DisplayName("Enabling excise persists exciseEnabled=true and exciseLicenseNo; disabling clears license number")
    void updateExciseSettingsLifecycle() {
        UpdateCompanyRequest enableReq = new UpdateCompanyRequest(
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                true, "  EX-KTM-2083-99  ");

        ResponseEntity<CompanyResponse> enabledRes = controller.updateCompany(10L, enableReq);
        assertThat(enabledRes.getBody()).isNotNull();
        assertThat(enabledRes.getBody().exciseEnabled()).isTrue();
        assertThat(enabledRes.getBody().exciseLicenseNo()).isEqualTo("EX-KTM-2083-99");

        UpdateCompanyRequest disableReq = new UpdateCompanyRequest(
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                false, "EX-KTM-2083-99");

        ResponseEntity<CompanyResponse> disabledRes = controller.updateCompany(10L, disableReq);
        assertThat(disabledRes.getBody()).isNotNull();
        assertThat(disabledRes.getBody().exciseEnabled()).isFalse();
        assertThat(disabledRes.getBody().exciseLicenseNo()).isNull();
    }
}
