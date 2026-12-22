package com.erp.platform.identity.application;

import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Single, shared enforcement point for branch-level data isolation.
 *
 * <p>Every branch-capable module routes its branch decisions through this guard
 * instead of re-implementing the logic. It composes the request-scoped
 * {@link CurrentBranchProvider} (which reads the trusted {@code X-Branch-Id}
 * header) with the assignment/ownership checks in {@link BranchAccessEvaluator}.
 *
 * <p>The guard is intentionally behaviour-preserving: it centralises the rules
 * that modules already applied inline, so adopting it does not change
 * authorization outcomes. Tightening (for example requiring a branch where one
 * was previously optional) is done per phase with tests, not here.
 *
 * @since 1.0.0
 */
@Component
@RequiredArgsConstructor
public class BranchScopeGuard {

    private final CurrentBranchProvider branchProvider;
    private final BranchAccessEvaluator branchAccessEvaluator;

    /**
     * Returns the branch that a write must be attributed to, throwing a 400
     * error when no branch is selected. Use on every create/mutate path of a
     * branch-scoped entity.
     *
     * @return the required branch id
     */
    public Long requireWritableBranch() {
        return branchProvider.getRequiredBranchId();
    }

    /**
     * Returns the currently selected branch, or {@code null} when the request
     * carries none. Use on read paths that may legitimately run without a
     * selected branch.
     *
     * @return the current branch id, or {@code null}
     */
    public Long currentBranchOrNull() {
        return BranchReadScope.currentBranchId();
    }

    /**
     * Resolves the branch a read should be scoped to, applying the centralised
     * read-scope policy (see {@link BranchReadScope#resolveReadBranchId()}).
     *
     * @return the branch id to scope reads to, or {@code null}
     */
    public Long resolveReadBranchId() {
        return BranchReadScope.resolveReadBranchId();
    }

    /**
     * Resolves and authorizes the branch for a single-branch write operation.
     *
     * <p>Enforces {@code X-Branch-Id} ({@link BranchContext}) as the single source
     * of truth: if a branch is selected in the request context, any non-null
     * {@code requestedBranchId} must match it (otherwise 403) and a {@code null}
     * payload value resolves to the selected branch. If no branch is selected in
     * {@link BranchContext}, throws 400 {@link MissingBranchContextException}.
     *
     * @param requestedBranchId optional branch id from the request DTO
     * @return the authorized branch id to persist
     */
    public Long resolveWritableBranch(Long requestedBranchId) {
        Long selectedBranch = branchProvider.getRequiredBranchId();
        if (requestedBranchId != null && !selectedBranch.equals(requestedBranchId)) {
            throw new UnauthorizedBranchAccessException(
                    "Branch " + requestedBranchId + " does not match selected branch " + selectedBranch);
        }
        BranchContext.BranchScope scope = BranchContext.getScope();
        if (scope == null || !scope.isAuthorizedFor(selectedBranch)) {
            branchAccessEvaluator.verifyBranchAccess(selectedBranch);
        }
        return selectedBranch;
    }

    /**
     * Requires an active, selected branch for a strict single-branch read path.
     *
     * @return the active branch id
     * @throws MissingBranchContextException when no branch is selected
     */
    public Long requireReadableBranch() {
        return branchProvider.getRequiredBranchId();
    }

    /**
     * Resolves an authorized branch id for read/report queries that accept an
     * optional query parameter.
     *
     * @param requestedBranchId      optional query parameter branch id
     * @param allowCompanyWideForAll whether {@code ROLE_OWNER}/{@code ROLE_SUPER_ADMIN}
     *                               may omit branch to view company-wide data
     * @return the single branch id to filter by, or {@code null} only when
     *         {@code allowCompanyWideForAll} is true and caller has all-branch access
     */
    public Long resolveAuthorizedReadBranch(Long requestedBranchId, boolean allowCompanyWideForAll) {
        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null) {
            if (requestedBranchId != null && !selectedBranch.equals(requestedBranchId)) {
                throw new UnauthorizedBranchAccessException(
                        "Branch " + requestedBranchId + " does not match selected branch " + selectedBranch);
            }
            BranchContext.BranchScope scope = BranchContext.getScope();
            if (scope == null || !scope.isAuthorizedFor(selectedBranch)) {
                branchAccessEvaluator.verifyBranchAccess(selectedBranch);
            }
            return selectedBranch;
        }
        if (requestedBranchId != null) {
            branchAccessEvaluator.verifyBranchAccess(requestedBranchId);
            return requestedBranchId;
        }
        if (allowCompanyWideForAll && hasAllBranchAccess()) {
            return null;
        }
        throw new MissingBranchContextException();
    }

    /**
     * Resolves an authorized branch id for read/report queries that accept an
     * optional query parameter and an explicit {@code includeAllBranches}
     * consolidated toggle.
     *
     * @param requestedBranchId   optional query parameter branch id
     * @param includeAllBranches  whether the caller explicitly requests company-wide consolidated data
     * @return the single branch id to filter by, or {@code null} only when
     *         {@code includeAllBranches} is {@code true} and caller has all-branch access
     */
    public Long resolveAuthorizedReadBranchWithConsolidated(Long requestedBranchId, boolean includeAllBranches) {
        if (includeAllBranches) {
            if (!hasAllBranchAccess()) {
                throw new UnauthorizedBranchAccessException(
                        "Company-wide consolidated view requires Head Office / company-wide admin privileges");
            }
            return null;
        }
        return resolveAuthorizedReadBranch(requestedBranchId, false);
    }

    /**
     * Returns {@code true} when the active caller holds {@code ROLE_OWNER} or
     * {@code ROLE_SUPER_ADMIN} (the only roles allowed company-wide visibility).
     */
    public boolean hasAllBranchAccess() {
        BranchContext.BranchScope scope = BranchContext.getScope();
        if (scope != null) {
            return scope.allBranchesAllowed();
        }
        return branchAccessEvaluator.hasAllBranchAccess();
    }

    /**
     * Returns the current read policy, deriving it from {@link BranchContext} or
     * evaluating from the current user's assignments when the filter did not
     * populate a scope snapshot.
     */
    public BranchReadScope.BranchReadPolicy resolveReadPolicy() {
        BranchReadScope.BranchReadPolicy policy = BranchReadScope.resolveReadPolicy();
        if (policy != null) {
            return policy;
        }
        if (hasAllBranchAccess()) {
            return new BranchReadScope.BranchReadPolicy.CompanyWide();
        }
        return new BranchReadScope.BranchReadPolicy.RestrictedBranches(branchAccessEvaluator.resolveAllowedBranchIds());
    }

    /**
     * Validates that a record's branch belongs to the active selected branch (when
     * one is set) and that the caller is authorized to access the record's branch.
     *
     * @param entityBranchId the entity's owning branch id (may be {@code null})
     */
    public void assertEntityBranchAccess(Long entityBranchId) {
        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && entityBranchId != null && !selectedBranch.equals(entityBranchId)) {
            throw new UnauthorizedBranchAccessException(
                    "Record does not belong to branch " + selectedBranch);
        }
        if (entityBranchId != null) {
            assertBranchAccess(entityBranchId);
        } else if (selectedBranch == null && !hasAllBranchAccess()) {
            throw new MissingBranchContextException();
        }
    }

    /**
     * Verifies the current user is authorized for the given branch.
     *
     * @param branchId the branch to check (ignored when {@code null})
     */
    public void assertBranchAccess(Long branchId) {
        if (branchId == null) {
            return;
        }
        BranchContext.BranchScope scope = BranchContext.getScope();
        if (scope != null) {
            if (branchId.equals(scope.selectedBranchId())) {
                return;
            }
            if (!scope.allBranchesAllowed() && scope.allowedBranchIds().contains(branchId)) {
                return;
            }
        }
        branchAccessEvaluator.verifyBranchAccess(branchId);
    }

    /**
     * Verifies the current user is authorized for the given branch when the
     * tenant and company are already known. Mirrors the three-argument
     * {@code BranchAccessEvaluator.verifyBranchAccess} overload.
     *
     * @param tenantId  the active tenant id
     * @param companyId the active company id
     * @param branchId  the branch to check (ignored when {@code null})
     */
    public void assertBranchAccess(Long tenantId, Long companyId, Long branchId) {
        if (branchId == null) {
            return;
        }
        branchAccessEvaluator.verifyBranchAccess(tenantId, companyId, branchId);
    }

    /**
     * Validates that a branch belongs to the given tenant and company for
     * trusted system/background processing where no interactive user assignment
     * is available. Delegates to {@link BranchAccessEvaluator#verifyBranchOwnership}.
     *
     * @param tenantId  the tenant id
     * @param companyId the company id
     * @param branchId  the branch id to validate (ignored when {@code null})
     */
    public void verifyBranchOwnership(Long tenantId, Long companyId, Long branchId) {
        branchAccessEvaluator.verifyBranchOwnership(tenantId, companyId, branchId);
    }

    /**
     * Validates that a warehouse-scoped record is being accessed through an
     * authorized branch.
     *
     * <p>The effective branch is the explicitly supplied selection when present,
     * otherwise the request's branch context. A mismatch between the effective
     * branch and the warehouse's owning branch is rejected, and both the
     * effective branch and the warehouse branch must be authorized. A
     * {@code null} warehouse branch (company-level warehouse) is not
     * branch-checked, matching the historical behaviour.
     *
     * @param warehouseBranchId  the warehouse's owning branch id (may be {@code null})
     * @param selectedBranchId   the branch explicitly selected by the caller (may be {@code null})
     */
    public void assertWarehouseBranchAccess(Long warehouseBranchId, Long selectedBranchId) {
        Long effectiveBranch = selectedBranchId != null ? selectedBranchId : BranchContext.getBranchId();
        if (effectiveBranch != null && warehouseBranchId != null
                && !effectiveBranch.equals(warehouseBranchId)) {
            throw new UnauthorizedBranchAccessException(
                    "Warehouse does not belong to branch " + effectiveBranch);
        }
        if (effectiveBranch != null && warehouseBranchId != null) {
            branchAccessEvaluator.verifyBranchAccess(effectiveBranch);
        }
        if (warehouseBranchId != null) {
            branchAccessEvaluator.verifyBranchAccess(warehouseBranchId);
        }
    }

    /**
     * Write-path variant of {@link #assertWarehouseBranchAccess} that additionally
     * requires a branch whenever the warehouse is branch-scoped.
     *
     * <p>A branch-scoped warehouse ({@code warehouseBranchId != null}) must be
     * written through an authorized branch; a {@code null} selected branch is
     * rejected with a 400 instead of silently skipping the check. A company-level
     * warehouse ({@code warehouseBranchId == null}) remains writable without a
     * selected branch.
     *
     * @param warehouseBranchId the warehouse's owning branch id (may be {@code null})
     * @param selectedBranchId  the branch explicitly selected by the caller (may be {@code null})
     */
    public void assertWarehouseWriteAccess(Long warehouseBranchId, Long selectedBranchId) {
        Long effectiveBranch = selectedBranchId != null ? selectedBranchId : BranchContext.getBranchId();
        if (warehouseBranchId != null && effectiveBranch == null) {
            throw new MissingBranchContextException();
        }
        assertWarehouseBranchAccess(warehouseBranchId, selectedBranchId);
    }
}