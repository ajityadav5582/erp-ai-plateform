package com.erp.platform.common.tenancy;

import java.util.Set;

/**
 * Context for managing branch information in a multi-tenant application.
 *
 * <p>This class provides thread-local storage for the current branch ID and
 * evaluated {@link BranchScope}, enabling branch-scoped operations across the
 * application. The branch is the third level of scoping after tenant and
 * company: a user operates on one or more branches within the active company,
 * and every write operation is attributed to the branch selected via the
 * {@code X-Branch-Id} header.
 *
 * <p>The value is trusted because it is only ever populated from the header
 * by the {@code BranchFilter}, never from a request body or query parameter.
 * Callers must still combine it with the tenant id and company id, so a
 * header pointing at another tenant's or company's branch cannot be used
 * to read or mutate that branch's data.
 *
 * @since 1.0.0
 */
public final class BranchContext {

    private static final ThreadLocal<Long> CURRENT_BRANCH = new ThreadLocal<>();
    private static final ThreadLocal<BranchScope> CURRENT_SCOPE = new ThreadLocal<>();

    /**
     * Immutable per-request branch authorization snapshot populated by {@code BranchFilter}.
     *
     * @param selectedBranchId   the validated {@code X-Branch-Id} header, or {@code null} when absent
     * @param allowedBranchIds   branch ids the user is authorized to access in the active company
     * @param allBranchesAllowed {@code true} only for {@code ROLE_OWNER}, {@code ROLE_TENANT_ADMIN}, or {@code ROLE_SUPER_ADMIN}
     */
    public record BranchScope(
            Long selectedBranchId,
            Set<Long> allowedBranchIds,
            boolean allBranchesAllowed
    ) {
        public BranchScope {
            allowedBranchIds = allowedBranchIds == null ? Set.of() : Set.copyOf(allowedBranchIds);
        }

        public boolean isAuthorizedFor(Long branchId) {
            if (branchId == null) {
                return false;
            }
            return allBranchesAllowed || allowedBranchIds.contains(branchId);
        }
    }

    private BranchContext() {
        // Utility class
    }

    /**
     * Sets the current branch ID.
     *
     * @param branchId the branch ID
     */
    public static void setBranchId(Long branchId) {
        if (branchId == null) {
            CURRENT_BRANCH.remove();
        } else {
            CURRENT_BRANCH.set(branchId);
        }
        BranchScope existing = CURRENT_SCOPE.get();
        if (existing != null) {
            CURRENT_SCOPE.set(new BranchScope(branchId, existing.allowedBranchIds(), existing.allBranchesAllowed()));
        }
    }

    /**
     * Sets the evaluated per-request branch scope.
     *
     * @param scope the evaluated branch scope, or {@code null} to clear
     */
    public static void setScope(BranchScope scope) {
        if (scope == null) {
            clear();
            return;
        }
        CURRENT_SCOPE.set(scope);
        if (scope.selectedBranchId() != null) {
            CURRENT_BRANCH.set(scope.selectedBranchId());
        } else {
            CURRENT_BRANCH.remove();
        }
    }

    /**
     * Gets the evaluated per-request branch scope, or {@code null} if not populated.
     *
     * @return the current branch scope, or {@code null}
     */
    public static BranchScope getScope() {
        return CURRENT_SCOPE.get();
    }

    /**
     * Gets the current branch ID.
     *
     * @return the branch ID, or null if not set
     */
    public static Long getBranchId() {
        BranchScope scope = CURRENT_SCOPE.get();
        if (scope != null && scope.selectedBranchId() != null) {
            return scope.selectedBranchId();
        }
        return CURRENT_BRANCH.get();
    }

    /**
     * Clears the current branch ID and scope.
     */
    public static void clear() {
        CURRENT_BRANCH.remove();
        CURRENT_SCOPE.remove();
    }
}