package com.erp.platform.business.context;

/**
 * Explicit branch read-scope filter resolved by {@link BranchContextResolver}.
 *
 * @param branchId          single branch ID to filter by, or {@code null} when {@code allBranches} is {@code true}
 * @param allBranches       {@code true} for company-wide consolidated reads (admin/owner only)
 * @param includeUnbranched {@code true} when legacy rows with {@code branch_id IS NULL} should be included
 *                          (consolidated reads or Head Office reads)
 */
public record BranchReadFilter(
        Long branchId,
        boolean allBranches,
        boolean includeUnbranched
) {
    public static BranchReadFilter singleBranch(long branchId, boolean includeUnbranched) {
        return new BranchReadFilter(branchId, false, includeUnbranched);
    }

    public static BranchReadFilter allBranches(boolean includeUnbranched) {
        return new BranchReadFilter(null, true, includeUnbranched);
    }
}
