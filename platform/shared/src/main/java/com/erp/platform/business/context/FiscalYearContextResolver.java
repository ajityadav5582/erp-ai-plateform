package com.erp.platform.business.context;

import java.time.LocalDate;

/**
 * SPI implemented by identity infrastructure to validate and resolve the
 * effective fiscal year ID for the active {@code (tenantId, companyId)} scope.
 *
 * <p>Prevents stale, inactive, locked, or cross-company {@code X-Fiscal-Year-Id}
 * headers from being persisted by defaulting or overriding them to the company's
 * currently active fiscal year.
 */
public interface FiscalYearContextResolver {

    /**
     * Resolves the effective fiscal year ID for the given tenant and company scope.
     *
     * @param tenantId              current tenant ID
     * @param companyId             current company ID
     * @param requestedFiscalYearId optional fiscal year ID from {@code X-Fiscal-Year-Id}
     * @param requireActive         when {@code true}, ensures an active, unlocked fiscal
     *                              year is returned rather than a stale/inactive/cross-company id
     * @return resolved fiscal year ID, or {@code requestedFiscalYearId} / {@code null}
     *         when no company fiscal year metadata is available
     */
    Long resolveFiscalYearId(Long tenantId, Long companyId, Long requestedFiscalYearId, boolean requireActive);

    /**
     * Verifies that the target fiscal year (and, when supplied, any fiscal period covering
     * {@code transactionDate}) is not locked. Throws {@code FiscalYearOperationException} (409)
     * if locked.
     */
    default void assertFiscalYearWritable(Long tenantId, Long companyId, Long fiscalYearId, LocalDate transactionDate) {
        // Optional hook; implementations backed by company_fiscal_years enforce lock state.
    }
}
