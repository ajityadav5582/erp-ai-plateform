package com.erp.platform.identity.application;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.tenancy.FiscalYearContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.interfaces.rest.filter.FiscalYearFilter;
import com.erp.platform.security.authentication.AuthenticatedUser;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FiscalYearFilterAndGuardTest {

    private static final Long TENANT_ID = 10L;
    private static final Long COMPANY_ID = 20L;

    @Mock
    private CompanyFiscalYearRepository fiscalYearRepository;

    @AfterEach
    void tearDown() {
        FiscalYearContext.clear();
        RequestContext.clear();
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("FiscalYearFilter populates request snapshot once, serves BusinessContextAccessor without re-querying, and clears after request")
    void filterPopulatesSnapshotOnceAndClears() throws Exception {
        CompanyFiscalYear oldLocked = fiscalYear(1L, "2080-81", LocalDate.of(2023, 7, 17), false, true);
        CompanyFiscalYear activeUnlocked = fiscalYear(6L, "2082-83", LocalDate.of(2025, 7, 17), true, false);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of(activeUnlocked, oldLocked));

        IdentityFiscalYearContextResolver resolver = new IdentityFiscalYearContextResolver(fiscalYearRepository);
        FiscalYearFilter filter = new FiscalYearFilter(resolver);

        BusinessContextAccessor accessor = new BusinessContextAccessor();
        Field resolverField = BusinessContextAccessor.class.getDeclaredField("fiscalYearContextResolver");
        resolverField.setAccessible(true);
        resolverField.set(accessor, resolver);

        authenticateAndBindScope("6");

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/procurement/purchase-orders");
        request.addHeader(FiscalYearFilter.HEADER_FISCAL_YEAR_ID, "6");
        MockHttpServletResponse response = new MockHttpServletResponse();

        AtomicReference<Long> resolvedInsideChain = new AtomicReference<>();
        AtomicReference<FiscalYearContext.FiscalYearSnapshot> snapshotInsideChain = new AtomicReference<>();
        FilterChain chain = (req, res) -> {
            snapshotInsideChain.set(FiscalYearContext.getSnapshot());
            resolvedInsideChain.set(accessor.requireWritableFiscalYearId(LocalDate.of(2025, 8, 1)));
        };

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(snapshotInsideChain.get()).isNotNull();
        assertThat(resolvedInsideChain.get()).isEqualTo(6L);
        assertThat(FiscalYearContext.getSnapshot()).isNull();

        // Write carrying locked historical X-Fiscal-Year-Id=1 must be rejected even when active 6 is unlocked
        RequestContext.setFiscalYearId("1");
        MockHttpServletRequest lockedHistWrite = new MockHttpServletRequest("POST", "/api/v1/procurement/purchase-orders");
        lockedHistWrite.addHeader(FiscalYearFilter.HEADER_FISCAL_YEAR_ID, "1");
        MockHttpServletResponse lockedHistRes = new MockHttpServletResponse();
        filter.doFilter(lockedHistWrite, lockedHistRes, (req, res) -> {});
        assertThat(lockedHistRes.getStatus()).isEqualTo(409);
        assertThat(lockedHistRes.getContentAsString()).contains("FISCAL_YEAR_LOCKED");

        verify(fiscalYearRepository, org.mockito.Mockito.times(2))
                .findByTenantIdAndCompanyIdOrderByStartDateDesc(TENANT_ID, COMPANY_ID);
        verifyNoMoreInteractions(fiscalYearRepository);
    }

    @Test
    @DisplayName("FiscalYearFilter rejects malformed X-Fiscal-Year-Id header with 400")
    void filterRejectsMalformedHeader() throws Exception {
        IdentityFiscalYearContextResolver resolver = new IdentityFiscalYearContextResolver(fiscalYearRepository);
        FiscalYearFilter filter = new FiscalYearFilter(resolver);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/reports/purchase-register");
        request.addHeader(FiscalYearFilter.HEADER_FISCAL_YEAR_ID, "not-a-number");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> {};

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsString()).contains("FISCAL_YEAR_ID_INVALID");
    }

    @Test
    @DisplayName("FiscalYearFilter blocks writes to locked active fiscal year with 409, while allowing historical GET reports")
    void filterBlocksLockedWriteAndAllowsHistoricalRead() throws Exception {
        CompanyFiscalYear lockedYear = fiscalYear(6L, "2082-83", LocalDate.of(2025, 7, 17), true, true);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of(lockedYear));

        IdentityFiscalYearContextResolver resolver = new IdentityFiscalYearContextResolver(fiscalYearRepository);
        FiscalYearFilter filter = new FiscalYearFilter(resolver);

        authenticateAndBindScope("6");

        MockHttpServletRequest writeRequest = new MockHttpServletRequest("POST", "/api/v1/procurement/purchase-orders");
        writeRequest.addHeader(FiscalYearFilter.HEADER_FISCAL_YEAR_ID, "6");
        MockHttpServletResponse writeResponse = new MockHttpServletResponse();
        filter.doFilter(writeRequest, writeResponse, (req, res) -> {});

        assertThat(writeResponse.getStatus()).isEqualTo(409);
        assertThat(writeResponse.getContentAsString()).contains("FISCAL_YEAR_LOCKED");

        MockHttpServletRequest readRequest = new MockHttpServletRequest("GET", "/api/v1/reports/purchase-register");
        readRequest.addHeader(FiscalYearFilter.HEADER_FISCAL_YEAR_ID, "6");
        MockHttpServletResponse readResponse = new MockHttpServletResponse();
        AtomicReference<Long> readFiscalYearId = new AtomicReference<>();
        filter.doFilter(readRequest, readResponse, (req, res) -> {
            readFiscalYearId.set(new FiscalYearScopeGuard(resolver).resolveReadFiscalYearId());
        });

        assertThat(readResponse.getStatus()).isEqualTo(200);
        assertThat(readFiscalYearId.get()).isEqualTo(6L);
    }

    @Test
    @DisplayName("FiscalYearScopeGuard rejects transaction dates inside a locked fiscal period")
    void guardRejectsLockedPeriodForTransactionDate() {
        CompanyFiscalYear lockedYear = fiscalYear(6L, "2082-83", LocalDate.of(2025, 7, 17), true, true);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of(lockedYear));

        IdentityFiscalYearContextResolver resolver = new IdentityFiscalYearContextResolver(fiscalYearRepository);
        FiscalYearScopeGuard guard = new FiscalYearScopeGuard(resolver);

        authenticateAndBindScope("6");

        assertThatThrownBy(() -> guard.assertFiscalYearWritable(6L, LocalDate.of(2025, 8, 1)))
                .isInstanceOf(FiscalYearOperationException.class)
                .hasMessageContaining("locked fiscal year");
    }

    @Test
    @DisplayName("FiscalYearScopeGuard rejects transaction dates outside active fiscal year bounds with FISCAL_YEAR_OUT_OF_RANGE")
    void guardRejectsTransactionDateOutsideFiscalYearBounds() {
        CompanyFiscalYear activeYear = fiscalYear(7L, "2083-84", LocalDate.of(2026, 7, 17), true, false);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of(activeYear));

        IdentityFiscalYearContextResolver resolver = new IdentityFiscalYearContextResolver(fiscalYearRepository);
        FiscalYearScopeGuard guard = new FiscalYearScopeGuard(resolver);

        authenticateAndBindScope("7");

        assertThatThrownBy(() -> guard.assertFiscalYearWritable(7L, LocalDate.of(2024, 1, 1)))
                .isInstanceOf(FiscalYearOperationException.class)
                .satisfies(ex -> {
                    FiscalYearOperationException fyEx = (FiscalYearOperationException) ex;
                    assertThat(fyEx.getErrorCode()).isEqualTo("FISCAL_YEAR_OUT_OF_RANGE");
                });
    }

    @Test
    @DisplayName("FiscalYearFilter allows bootstrap GET endpoints with stale or cross-company X-Fiscal-Year-Id, while rejecting non-bootstrap reads with 403")
    void filterAllowsBootstrapReadsWithStaleFiscalYearHeader() throws Exception {
        CompanyFiscalYear activeUnlocked = fiscalYear(6L, "2082-83", LocalDate.of(2025, 7, 17), true, false);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of(activeUnlocked));

        IdentityFiscalYearContextResolver resolver = new IdentityFiscalYearContextResolver(fiscalYearRepository);
        FiscalYearFilter filter = new FiscalYearFilter(resolver);

        authenticateAndBindScope("99999");

        List<String> bootstrapPaths = List.of(
                "/api/v1/identity/companies",
                "/api/v1/identity/companies/20/fiscal-years",
                "/api/v1/identity/auth/me",
                "/api/v1/identity/fiscal-years"
        );

        for (String path : bootstrapPaths) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", path);
            req.addHeader(FiscalYearFilter.HEADER_FISCAL_YEAR_ID, "99999");
            MockHttpServletResponse res = new MockHttpServletResponse();
            AtomicReference<FiscalYearContext.FiscalYearSnapshot> insideSnapshot = new AtomicReference<>();

            filter.doFilter(req, res, (r, s) -> insideSnapshot.set(FiscalYearContext.getSnapshot()));

            assertThat(res.getStatus()).as("Expected 200 on bootstrap path %s", path).isEqualTo(200);
            assertThat(insideSnapshot.get()).isNotNull();
            assertThat(insideSnapshot.get().activeFiscalYearId()).isEqualTo(6L);
            assertThat(insideSnapshot.get().requestedFiscalYearId()).isNull();
            assertThat(FiscalYearContext.getSnapshot()).isNull();
        }

        // Non-bootstrap endpoint still rejects unowned X-Fiscal-Year-Id with 403
        MockHttpServletRequest reportReq = new MockHttpServletRequest("GET", "/api/v1/reports/purchase-register");
        reportReq.addHeader(FiscalYearFilter.HEADER_FISCAL_YEAR_ID, "99999");
        MockHttpServletResponse reportRes = new MockHttpServletResponse();
        filter.doFilter(reportReq, reportRes, (r, s) -> {});

        assertThat(reportRes.getStatus()).isEqualTo(403);
        assertThat(reportRes.getContentAsString()).contains("FISCAL_YEAR_ACCESS_DENIED");
    }

    private void authenticateAndBindScope(String headerFyId) {
        AuthenticatedUser user = mock(AuthenticatedUser.class);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "token", List.of())
        );
        TenantContext.setTenantId(String.valueOf(TENANT_ID));
        RequestContext.setTenantId(String.valueOf(TENANT_ID));
        RequestContext.setCompanyId(String.valueOf(COMPANY_ID));
        RequestContext.setFiscalYearId(headerFyId);
    }

    private CompanyFiscalYear fiscalYear(Long id, String code, LocalDate startDate, boolean active, boolean locked) {
        CompanyFiscalYear fy = CompanyFiscalYear.create(
                TENANT_ID,
                COMPANY_ID,
                (short) 1,
                "FY " + code,
                code,
                "2080-04-01",
                "2081-03-31",
                startDate,
                startDate.plusYears(1).minusDays(1),
                FiscalYearType.NEPALI_BS
        );
        if (active) {
            fy.activate();
        }
        if (locked) {
            fy.lock("closing");
        }
        ReflectionTestUtils.setField(fy, "id", id);
        return fy;
    }
}
