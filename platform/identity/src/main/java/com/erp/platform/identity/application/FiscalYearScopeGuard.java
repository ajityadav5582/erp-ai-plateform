package com.erp.platform.identity.application;

import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.tenancy.FiscalYearContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.security.context.BusinessContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Shared enforcement point for fiscal-year scoping and lock validation, analogous
 * to {@link BranchScopeGuard}.
 *
 * <p>Composes request-scoped {@link FiscalYearContext} (populated once per request by
 * {@code FiscalYearFilter}) with {@link IdentityFiscalYearContextResolver}.
 */
@Component
@RequiredArgsConstructor
public class FiscalYearScopeGuard {

    private final IdentityFiscalYearContextResolver fiscalYearContextResolver;

    /**
     * Resolves the company's active fiscal year ID, or {@code null} when no company
     * fiscal years are configured and no header was provided.
     */
    public Long resolveActiveFiscalYearId() {
        Long tenantId = findTenantId();
        Long companyId = BusinessContext.getCompanyId();
        Long requested = BusinessContext.getFiscalYearId();
        return fiscalYearContextResolver.resolveFiscalYearId(tenantId, companyId, requested, true);
    }

    /**
     * Resolves a required active fiscal year ID and asserts that neither the fiscal year
     * nor any fiscal period covering {@code transactionDate} is locked.
     */
    public Long requireWritableFiscalYearId(LocalDate transactionDate) {
        Long fiscalYearId = resolveActiveFiscalYearId();
        if (fiscalYearId == null || fiscalYearId <= 0) {
            throw FiscalYearOperationException.missingContext();
        }
        assertFiscalYearWritable(fiscalYearId, transactionDate);
        return fiscalYearId;
    }

    /**
     * Resolves the fiscal year ID for read/report queries (permitting historical inactive
     * or locked periods that belong to the active company).
     */
    public Long resolveReadFiscalYearId() {
        return resolveReadFiscalYearId(null);
    }

    /**
     * Resolves and validates an explicit read {@code fiscalYearId} query parameter against
     * {@code (tenantId, companyId)}, rejecting {@code <= 0} as invalid and defaulting to the
     * header/active fiscal year when {@code requestedFiscalYearId} is {@code null}.
     */
    public Long resolveReadFiscalYearId(Long requestedFiscalYearId) {
        Long tenantId = findTenantId();
        Long companyId = BusinessContext.getCompanyId();
        if (requestedFiscalYearId != null) {
            if (requestedFiscalYearId <= 0) {
                throw FiscalYearOperationException.invalidId(String.valueOf(requestedFiscalYearId));
            }
            return fiscalYearContextResolver.resolveFiscalYearId(tenantId, companyId, requestedFiscalYearId, false);
        }
        Long headerRequested = BusinessContext.getFiscalYearId();
        return fiscalYearContextResolver.resolveFiscalYearId(tenantId, companyId, headerRequested, false);
    }

    /**
     * Asserts that {@code fiscalYearId} and {@code transactionDate} are not locked.
     */
    public void assertFiscalYearWritable(Long fiscalYearId, LocalDate transactionDate) {
        Long tenantId = findTenantId();
        Long companyId = BusinessContext.getCompanyId();
        fiscalYearContextResolver.assertFiscalYearWritable(tenantId, companyId, fiscalYearId, transactionDate);
    }

    private Long findTenantId() {
        String raw = TenantContext.getTenantId();
        if (raw == null || raw.isBlank()) {
            raw = RequestContext.getTenantId();
        }
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
