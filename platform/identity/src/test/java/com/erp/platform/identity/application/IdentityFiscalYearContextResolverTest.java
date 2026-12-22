package com.erp.platform.identity.application;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdentityFiscalYearContextResolverTest {

    private static final Long TENANT_ID = 10L;
    private static final Long COMPANY_ID = 20L;

    @Mock
    private CompanyFiscalYearRepository fiscalYearRepository;

    @AfterEach
    void tearDown() {
        RequestContext.clear();
        TenantContext.clear();
    }

    @Test
    @DisplayName("Overrides stale/inactive X-Fiscal-Year-Id=1 with company's active fiscal year 6")
    void overridesInactiveFiscalYearIdWithActiveYear() {
        CompanyFiscalYear oldYear = fiscalYear(1L, "2080-81", LocalDate.of(2023, 7, 17), false, false);
        CompanyFiscalYear activeYear = fiscalYear(6L, "2082-83", LocalDate.of(2025, 7, 17), true, false);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of(activeYear, oldYear));

        BusinessContextAccessor accessor = wiredAccessor();
        bindRequestContext("1");

        assertThat(accessor.findFiscalYearId()).isEqualTo(6L);
        assertThat(accessor.getFiscalYearId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("Legacy multi-active rows resolve to newest active fiscal year 6 even if header sends 1")
    void resolvesNewestActiveWhenLegacySeedHasMultipleActiveRows() {
        CompanyFiscalYear legacyActiveOld = fiscalYear(1L, "2080-81", LocalDate.of(2023, 7, 17), true, false);
        CompanyFiscalYear newestActive = fiscalYear(6L, "2082-83", LocalDate.of(2025, 7, 17), true, false);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of(newestActive, legacyActiveOld));

        BusinessContextAccessor accessor = wiredAccessor();
        bindRequestContext("1");

        assertThat(accessor.findFiscalYearId()).isEqualTo(6L);
    }

    @Test
    @DisplayName("Rejects cross-company X-Fiscal-Year-Id with FISCAL_YEAR_ACCESS_DENIED instead of falling back")
    void rejectsCrossCompanyFiscalYearId() {
        CompanyFiscalYear companyActive = fiscalYear(6L, "2082-83", LocalDate.of(2025, 7, 17), true, false);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of(companyActive));

        BusinessContextAccessor accessor = wiredAccessor();
        bindRequestContext("1");

        assertThatThrownBy(accessor::findFiscalYearId)
                .isInstanceOf(FiscalYearOperationException.class)
                .hasMessageContaining("does not belong to company");
        assertThatThrownBy(accessor::getFiscalYearId)
                .isInstanceOf(FiscalYearOperationException.class)
                .hasMessageContaining("does not belong to company");
    }

    @Test
    @DisplayName("Resolves active fiscal year 6 when X-Fiscal-Year-Id header is omitted")
    void resolvesActiveFiscalYearWhenHeaderOmitted() {
        CompanyFiscalYear companyActive = fiscalYear(6L, "2082-83", LocalDate.of(2025, 7, 17), true, false);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of(companyActive));

        BusinessContextAccessor accessor = wiredAccessor();
        bindRequestContext(null);

        assertThat(accessor.findFiscalYearId()).isEqualTo(6L);
        assertThat(accessor.getFiscalYearId()).isEqualTo(6L);
    }

    @Test
    @DisplayName("Rejects X-Fiscal-Year-Id when company has no company_fiscal_years rows, and returns null when omitted")
    void rejectsHeaderWhenNoFiscalYearsConfigured() {
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of());

        BusinessContextAccessor accessor = wiredAccessor();
        bindRequestContext("6");

        assertThatThrownBy(accessor::findFiscalYearId)
                .isInstanceOf(FiscalYearOperationException.class)
                .hasMessageContaining("no fiscal years configured");
        assertThatThrownBy(accessor::getFiscalYearId)
                .isInstanceOf(FiscalYearOperationException.class)
                .hasMessageContaining("no fiscal years configured");

        RequestContext.clear();
        bindRequestContext(null);
        assertThat(accessor.findFiscalYearId()).isNull();
    }

    private BusinessContextAccessor wiredAccessor() {
        BusinessContextAccessor accessor = new BusinessContextAccessor();
        accessor.setFiscalYearContextResolver(new IdentityFiscalYearContextResolver(fiscalYearRepository));
        return accessor;
    }

    private void bindRequestContext(String fiscalYearHeader) {
        TenantContext.setTenantId(TENANT_ID.toString());
        RequestContext.setTenantId(TENANT_ID.toString());
        RequestContext.setCompanyId(COMPANY_ID.toString());
        if (fiscalYearHeader != null) {
            RequestContext.setFiscalYearId(fiscalYearHeader);
        }
    }

    private CompanyFiscalYear fiscalYear(Long id, String code, LocalDate startAd, boolean active, boolean locked) {
        CompanyFiscalYear fy = CompanyFiscalYear.create(
                TENANT_ID,
                COMPANY_ID,
                (short) 1,
                "FY " + code,
                code,
                "2080-04-01",
                "2081-03-31",
                startAd,
                startAd.plusYears(1).minusDays(1),
                FiscalYearType.NEPALI_BS
        );
        if (active) {
            fy.activate();
        }
        if (locked) {
            fy.lock("closing");
        }
        setId(fy, id);
        return fy;
    }

    private void setId(Object entity, Long id) {
        Class<?> type = entity.getClass();
        while (type != null) {
            try {
                Field idField = type.getDeclaredField("id");
                idField.setAccessible(true);
                idField.set(entity, id);
                return;
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException(ex);
            }
        }
        throw new IllegalStateException("No id field on " + entity.getClass());
    }
}
