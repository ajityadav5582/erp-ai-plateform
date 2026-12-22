package com.erp.business.reports.shared;

import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;

/**
 * Shared branch resolution helper for statutory report controllers.
 *
 * <p>Routes through {@link BranchScopeGuard} when present in Spring's runtime
 * context (rejecting both missing branch headers and mismatched query parameters)
 * while keeping the strict fallback for pure unit tests constructed without Spring.
 */
public final class ReportBranchSupport {

    private ReportBranchSupport() {
    }

    public static Long resolveStrictBranch(BranchScopeGuard branchScopeGuard, Long requestedBranchId) {
        return resolveBranch(branchScopeGuard, requestedBranchId, false);
    }

    public static Long resolveBranch(BranchScopeGuard branchScopeGuard,
                                     Long requestedBranchId,
                                     boolean includeAllBranches) {
        if (branchScopeGuard != null) {
            return branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(requestedBranchId, includeAllBranches);
        }
        if (includeAllBranches) {
            if (!(BranchReadScope.resolveReadPolicy() instanceof BranchReadScope.BranchReadPolicy.CompanyWide)) {
                throw new UnauthorizedBranchAccessException(
                        "Company-wide consolidated view requires Head Office / company-wide admin privileges");
            }
            return null;
        }
        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch == null) {
            throw new MissingBranchContextException();
        }
        if (requestedBranchId != null && !selectedBranch.equals(requestedBranchId)) {
            throw new UnauthorizedBranchAccessException(
                    "Branch " + requestedBranchId + " does not match selected branch " + selectedBranch);
        }
        return selectedBranch;
    }
}
