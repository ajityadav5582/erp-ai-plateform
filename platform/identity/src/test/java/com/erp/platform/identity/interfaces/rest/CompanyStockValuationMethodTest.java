package com.erp.platform.identity.interfaces.rest;

import com.erp.platform.identity.application.AuthorizationService;
import com.erp.platform.identity.application.CompanyService;
import com.erp.platform.identity.application.CurrentTenantProvider;
import com.erp.platform.identity.application.dto.CompanyResponse;
import com.erp.platform.identity.application.dto.UpdateCompanyRequest;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CompanyStockValuationMethodTest {

    private CompanyRepository companyRepository;
    private CompanyFiscalYearRepository fiscalYearRepository;
    private CompanyController controller;
    private Company company;

    @BeforeEach
    void setUp() {
        companyRepository = mock(CompanyRepository.class);
        CompanyService companyService = mock(CompanyService.class);
        CurrentTenantProvider tenantProvider = mock(CurrentTenantProvider.class);
        AuthorizationService authorizationService = mock(AuthorizationService.class);
        fiscalYearRepository = mock(CompanyFiscalYearRepository.class);

        when(tenantProvider.getCurrentTenantId()).thenReturn(1L);
        when(authorizationService.isAnyAdmin()).thenReturn(true);

        company = Company.create(1L, "C1", "Valuation Co");
        ReflectionTestUtils.setField(company, "id", 10L);

        when(companyRepository.findById(10L)).thenReturn(Optional.of(company));
        when(companyRepository.save(any(Company.class))).thenAnswer(inv -> inv.getArgument(0));

        controller = new CompanyController(companyRepository, companyService, tenantProvider);
        ReflectionTestUtils.setField(controller, "authorizationService", authorizationService);
        ReflectionTestUtils.setField(controller, "companyFiscalYearRepository", fiscalYearRepository);
    }

    private UpdateCompanyRequest requestWithMethod(String method) {
        return new UpdateCompanyRequest(
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                null, null, method);
    }

    private CompanyFiscalYear activeFy(Long id) {
        CompanyFiscalYear fy = CompanyFiscalYear.create(
                1L, 10L, (short) 1, "2083/84", "2083/84", "2083-04-01", "2084-03-31",
                LocalDate.of(2026, 7, 17), LocalDate.of(2027, 7, 16),
                FiscalYearType.NEPALI_BS);
        ReflectionTestUtils.setField(fy, "id", id);
        ReflectionTestUtils.setField(fy, "active", true);
        return fy;
    }

    @Test
    @DisplayName("Changing stockValuationMethod succeeds before first sale of active fiscal year")
    void changingMethodBeforeFirstSaleSucceeds() {
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(1L, 10L))
                .thenReturn(List.of(activeFy(5L)));

        ResponseEntity<CompanyResponse> res = controller.updateCompany(10L, requestWithMethod("FIFO"));

        assertThat(res.getBody()).isNotNull();
        assertThat(res.getBody().stockValuationMethod()).isEqualTo("FIFO");
        assertThat(res.getBody().stockValuationLockedFyId()).isNull();
    }

    @Test
    @DisplayName("Changing stockValuationMethod mid-year after first sale is rejected with 409 Conflict")
    void changingMethodMidYearAfterLockReturns409() {
        company.lockStockValuationForFiscalYear(5L);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(1L, 10L))
                .thenReturn(List.of(activeFy(5L)));

        assertThatThrownBy(() -> controller.updateCompany(10L, requestWithMethod("FIFO")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> {
                    ResponseStatusException rse = (ResponseStatusException) ex;
                    assertThat(rse.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(rse.getReason()).contains("Section 15");
                    assertThat(rse.getReason()).contains("1 Shrawan");
                });
    }

    @Test
    @DisplayName("Changing stockValuationMethod in a new fiscal year succeeds even when an earlier FY was locked")
    void changingMethodInNextFiscalYearSucceeds() {
        company.lockStockValuationForFiscalYear(4L);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(1L, 10L))
                .thenReturn(List.of(activeFy(5L)));

        ResponseEntity<CompanyResponse> res = controller.updateCompany(10L, requestWithMethod("FIFO"));

        assertThat(res.getBody()).isNotNull();
        assertThat(res.getBody().stockValuationMethod()).isEqualTo("FIFO");
    }
}
