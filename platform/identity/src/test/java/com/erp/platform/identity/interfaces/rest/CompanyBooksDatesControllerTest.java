package com.erp.platform.identity.interfaces.rest;

import com.erp.platform.identity.application.AuthorizationService;
import com.erp.platform.identity.application.CompanyService;
import com.erp.platform.identity.application.CurrentTenantProvider;
import com.erp.platform.identity.application.dto.CompanyResponse;
import com.erp.platform.identity.application.dto.UpdateCompanyRequest;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompanyBooksDatesControllerTest {

    @Mock private CompanyRepository companyRepository;
    @Mock private CompanyService companyService;
    @Mock private CurrentTenantProvider currentTenantProvider;
    @Mock private AuthorizationService authorizationService;

    private CompanyController controller;
    private Company company;

    @BeforeEach
    void setUp() {
        controller = new CompanyController(companyRepository, companyService, currentTenantProvider);
        ReflectionTestUtils.setField(controller, "authorizationService", authorizationService);

        company = Company.create(1L, "CMP1", "Test Co");
        ReflectionTestUtils.setField(company, "id", 10L);
        when(currentTenantProvider.getCurrentTenantId()).thenReturn(1L);
        when(companyRepository.findById(10L)).thenReturn(Optional.of(company));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Non-admin user cannot modify booksLockDate (403 Forbidden)")
    void nonAdminCannotModifyBooksLockDate() {
        when(authorizationService.isAnyAdmin()).thenReturn(false);
        UpdateCompanyRequest req = new UpdateCompanyRequest(
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null,
                LocalDate.of(2026, 8, 1), LocalDate.of(2026, 12, 1), false, false);

        assertThatThrownBy(() -> controller.updateCompany(10L, req))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    @DisplayName("Authorized admin updates booksStartDate and booksLockDate")
    void adminUpdatesBooksDates() {
        when(authorizationService.isAnyAdmin()).thenReturn(true);
        when(companyRepository.save(any(Company.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateCompanyRequest req = new UpdateCompanyRequest(
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null,
                LocalDate.of(2026, 8, 1), LocalDate.of(2026, 12, 1), false, false);

        CompanyResponse res = controller.updateCompany(10L, req).getBody();
        assertThat(res).isNotNull();
        assertThat(res.booksStartDate()).isEqualTo(LocalDate.of(2026, 8, 1));
        assertThat(res.booksLockDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(res.booksClosedUpTo()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(company.getBooksClosedUpTo()).isEqualTo(LocalDate.of(2026, 12, 1));
    }

    @Test
    @DisplayName("Clearing booksLockDate also clears booksClosedUpTo")
    void clearingBooksLockDateClearsBooksClosedUpTo() {
        when(authorizationService.isAnyAdmin()).thenReturn(true);
        company.updateBooksLockDate(LocalDate.of(2026, 12, 1));
        assertThat(company.getBooksClosedUpTo()).isEqualTo(LocalDate.of(2026, 12, 1));
        when(companyRepository.save(any(Company.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateCompanyRequest clearReq = new UpdateCompanyRequest(
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null,
                null, null, false, true);

        CompanyResponse res = controller.updateCompany(10L, clearReq).getBody();
        assertThat(res).isNotNull();
        assertThat(res.booksLockDate()).isNull();
        assertThat(res.booksClosedUpTo()).isNull();
        assertThat(company.getBooksClosedUpTo()).isNull();
    }

    @Test
    @DisplayName("booksLockDate earlier than booksStartDate is rejected with 400 Bad Request")
    void lockDateBeforeStartDateRejected() {
        when(authorizationService.isAnyAdmin()).thenReturn(true);
        UpdateCompanyRequest req = new UpdateCompanyRequest(
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null,
                LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 1), false, false);

        assertThatThrownBy(() -> controller.updateCompany(10L, req))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    @DisplayName("Advancing booksLockDate with PENDING/FAILED POS jobs on or before date fails with 409 Conflict")
    void advancingBooksLockDateBlockedByPendingPosJobs() {
        var preCheckPort = org.mockito.Mockito.mock(com.erp.platform.shared.pos.PosLockDatePreCheckPort.class);
        ReflectionTestUtils.setField(controller, "posLockDatePreCheckPort", preCheckPort);
        when(authorizationService.isAnyAdmin()).thenReturn(true);
        LocalDate targetLock = LocalDate.of(2026, 12, 31);
        when(preCheckPort.countBlockingJobsUpToDate(1L, 10L, targetLock)).thenReturn(3L);

        UpdateCompanyRequest req = new UpdateCompanyRequest(
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null,
                null, targetLock, false, false);

        assertThatThrownBy(() -> controller.updateCompany(10L, req))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> {
                    ResponseStatusException rse = (ResponseStatusException) ex;
                    assertThat(rse.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(rse.getReason()).contains("3 POS integration job(s) are still PENDING or FAILED");
                });
    }

    @Test
    @DisplayName("Advancing booksLockDate succeeds when all POS jobs on or before date are COMPLETED or CANCELLED (0 blocking)")
    void advancingBooksLockDateSucceedsWithZeroBlockingJobs() {
        var preCheckPort = org.mockito.Mockito.mock(com.erp.platform.shared.pos.PosLockDatePreCheckPort.class);
        ReflectionTestUtils.setField(controller, "posLockDatePreCheckPort", preCheckPort);
        when(authorizationService.isAnyAdmin()).thenReturn(true);
        LocalDate targetLock = LocalDate.of(2026, 12, 31);
        when(preCheckPort.countBlockingJobsUpToDate(1L, 10L, targetLock)).thenReturn(0L);
        when(companyRepository.save(any(Company.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateCompanyRequest req = new UpdateCompanyRequest(
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null,
                null, targetLock, false, false);

        var response = controller.updateCompany(10L, req);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().booksLockDate()).isEqualTo(targetLock);
    }
}
