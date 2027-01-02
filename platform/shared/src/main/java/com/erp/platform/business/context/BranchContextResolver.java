package com.erp.platform.business.context;

/**
 * Single-owner SPI implemented by identity infrastructure to resolve and validate
 * the effective branch ID, Head Office branch, sequence branch ID, and read scope
 * for the active {@code (tenantId, companyId)} scope.
 *
 * <p>Reads the per-request {@link com.erp.platform.common.tenancy.BranchContext.BranchSnapshot}
 * first so HTTP requests incur at most one database load while async jobs and tests
 * fall back cleanly to repository lookups.
 */
public interface BranchContextResolver {

    /**
     * Resolves a writable branch ID for the given company.
     *
     * <p>Validates {@code candidateBranchId > 0} belongs to {@code companyId} (and is
     * accessible to the caller), or falls back to {@code selectedBranchId} &rarr;
     * {@code headOfficeBranchId}.
     *
     * @param companyId         target company ID
     * @param candidateBranchId optional explicit branch ID from request payload or domain command
     * @return resolved, authorized writable branch ID
     */
    Long resolveWritableBranchId(Long companyId, Long candidateBranchId);

    /**
     * Resolves the Head Office branch ID for {@code (tenantId, companyId)}, checking
     * {@code is_head_office = TRUE} with fallback to {@code branch_code = 'HO'}.
     *
     * @param tenantId  tenant ID
     * @param companyId company ID
     * @return Head Office branch ID, or {@code null} if none exists
     */
    Long resolveHeadOfficeBranchId(Long tenantId, Long companyId);

    /**
     * Returns {@code true} when {@code branchId} is the Head Office branch for
     * {@code (tenantId, companyId)}, reading the cached {@code BranchSnapshot}
     * first whenever it matches the active scope.
     *
     * @param tenantId  tenant ID
     * @param companyId company ID
     * @param branchId  branch ID to check
     * @return {@code true} if {@code branchId} is the company's Head Office branch
     */
    boolean isHeadOfficeBranch(Long tenantId, Long companyId, Long branchId);

    /**
     * Resolves the branch ID used for document sequence allocation.
     *
     * <p>Never coerces branch-scoped sequences ({@code allowGlobal == false}) to {@code 0L}.
     *
     * @param companyId         company ID
     * @param candidateBranchId optional explicit branch ID
     * @param allowGlobal       whether a global ({@code 0L}) sequence bucket is permitted
     * @return resolved branch ID (or {@code 0L} only when {@code allowGlobal == true})
     */
    Long resolveSequenceBranchId(Long companyId, Long candidateBranchId, boolean allowGlobal);

    /**
     * Resolves the explicit read-scoping filter for queries and reports.
     *
     * @param requestedBranchId optional query-parameter branch filter
     * @param consolidated      {@code true} when company-wide consolidated data is requested
     * @return explicit {@link BranchReadFilter} describing branch vs consolidated filtering
     */
    BranchReadFilter resolveReadScope(Long requestedBranchId, boolean consolidated);
}
