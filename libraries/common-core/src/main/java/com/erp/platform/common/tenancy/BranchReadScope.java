package com.erp.platform.common.tenancy;

import java.util.Set;

/**
 * Single source of truth for <strong>read-side</strong> branch scoping.
 *
 * <p>The active branch value lives in {@link BranchContext} (populated only from
 * the validated {@code X-Branch-Id} header by the branch filter). This facade is
 * the one place that decides <em>which</em> branch a read should be scoped to, so
 * that policy (for example "no branch selected ⇒ restricted to assigned branches"
 * or "company-wide only for authorised owners/admins") can be changed once and
 * applies to every module.
 *
 * <p>It is intentionally static and null-safe: {@link #currentBranchId()} and
 * {@link #resolveReadBranchId()} never throw when no branch is selected, so read
 * paths can inspect the active selection without risking a {@link NullPointerException}
 * in tests or alternate compositions. Callers that must enforce non-null read
 * policies should use {@link #resolveReadPolicy()} or {@code BranchScopeGuard}.
 *
 * <p>Write paths must <strong>not</strong> use this class; they must require an
 * explicit branch through the guard's {@code requireWritableBranch()} or
 * {@code resolveWritableBranch(Long)}.
 *
 * @since 1.0.0
 */
public final class BranchReadScope {

    /**
     * Typed read-scoping policy eliminating ambiguity around {@code null} branch ids.
     */
    public sealed interface BranchReadPolicy
            permits BranchReadPolicy.SingleBranch, BranchReadPolicy.RestrictedBranches, BranchReadPolicy.CompanyWide {

        /** Scoped strictly to a single validated branch. */
        record SingleBranch(long branchId) implements BranchReadPolicy {}

        /** Scoped to the set of branches the caller is assigned to (may be empty). */
        record RestrictedBranches(Set<Long> branchIds) implements BranchReadPolicy {}

        /** Unrestricted company-wide read, granted only to {@code ROLE_OWNER} / {@code ROLE_SUPER_ADMIN}. */
        record CompanyWide() implements BranchReadPolicy {}
    }

    private BranchReadScope() {
        // Utility class
    }

    /**
     * Returns the branch the current read should be filtered by, or {@code null}
     * when the caller has not selected one.
     *
     * @return the branch id to scope reads to, or {@code null}
     */
    public static Long currentBranchId() {
        return BranchContext.getBranchId();
    }

    /**
     * Resolves the branch to scope a read to.
     *
     * @return the branch id to scope reads to, or {@code null}
     */
    public static Long resolveReadBranchId() {
        return currentBranchId();
    }

    /**
     * Resolves the explicit {@link BranchReadPolicy} from {@link BranchContext}, or
     * {@code null} if no branch scope has been initialized on this thread.
     *
     * @return the resolved read policy, or {@code null} when uninitialized
     */
    public static BranchReadPolicy resolveReadPolicy() {
        Long selected = BranchContext.getBranchId();
        if (selected != null) {
            return new BranchReadPolicy.SingleBranch(selected);
        }
        BranchContext.BranchScope scope = BranchContext.getScope();
        if (scope == null) {
            return null;
        }
        if (scope.allBranchesAllowed()) {
            return new BranchReadPolicy.CompanyWide();
        }
        return new BranchReadPolicy.RestrictedBranches(scope.allowedBranchIds());
    }
}