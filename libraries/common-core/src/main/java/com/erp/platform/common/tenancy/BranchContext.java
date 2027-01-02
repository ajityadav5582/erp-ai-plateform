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
    private static final ThreadLocal<BranchSnapshot> CURRENT_SNAPSHOT = new ThreadLocal<>();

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

    /**
     * Immutable per-request branch resolution snapshot populated once per HTTP request by
     * {@code BranchFilter} and read by {@code IdentityBranchContextResolver} and
     * {@code BusinessContextAccessor} without redundant repository queries.
     *
     * @param tenantId           the active tenant ID
     * @param companyId          the active company ID, or {@code null} before company selection/creation
     * @param headOfficeBranchId the company's Head Office branch ID ({@code is_head_office = true} / {@code branch_code = 'HO'})
     * @param selectedBranchId   the effective branch ID for this request
     * @param selectedHeadOffice {@code true} when {@code selectedBranchId} is the company's Head Office
     * @param requestedOwned     {@code true} when the request carried a valid, accessible {@code X-Branch-Id} for this company
     * @param allowedBranchIds   branch IDs accessible to the caller within {@code companyId}
     * @param allBranchesAllowed {@code true} for {@code ROLE_OWNER}, {@code ROLE_TENANT_ADMIN}, or {@code ROLE_SUPER_ADMIN}
     */
    public record BranchSnapshot(
            Long tenantId,
            Long companyId,
            Long headOfficeBranchId,
            Long selectedBranchId,
            boolean selectedHeadOffice,
            boolean requestedOwned,
            Set<Long> allowedBranchIds,
            boolean allBranchesAllowed
    ) {
        public BranchSnapshot {
            allowedBranchIds = allowedBranchIds == null ? Set.of() : Set.copyOf(allowedBranchIds);
        }

        public boolean matchesScope(Long tenantId, Long companyId) {
            return tenantId != null && companyId != null
                    && tenantId.equals(this.tenantId)
                    && companyId.equals(this.companyId);
        }

        public boolean isAuthorizedFor(Long branchId) {
            if (branchId == null) {
                return false;
            }
            return allBranchesAllowed || allowedBranchIds.contains(branchId);
        }

        public boolean isEmpty() {
            return companyId == null;
        }

        public static BranchSnapshot empty(Long tenantId) {
            return new BranchSnapshot(tenantId, null, null, null, false, false, Set.of(), false);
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
     * Sets the evaluated per-request branch snapshot and keeps the legacy
     * {@link BranchScope} and branch ID thread-locals synchronized.
     *
     * @param snapshot the evaluated branch snapshot, or {@code null} to clear the snapshot
     */
    public static void setSnapshot(BranchSnapshot snapshot) {
        if (snapshot == null) {
            CURRENT_SNAPSHOT.remove();
            return;
        }
        CURRENT_SNAPSHOT.set(snapshot);
        CURRENT_SCOPE.set(new BranchScope(
                snapshot.selectedBranchId(),
                snapshot.allowedBranchIds(),
                snapshot.allBranchesAllowed()));
        if (snapshot.selectedBranchId() != null) {
            CURRENT_BRANCH.set(snapshot.selectedBranchId());
        } else {
            CURRENT_BRANCH.remove();
        }
    }

    /**
     * Gets the evaluated per-request branch snapshot, or {@code null} if not populated.
     *
     * @return the current branch snapshot, or {@code null}
     */
    public static BranchSnapshot getSnapshot() {
        return CURRENT_SNAPSHOT.get();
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
        BranchSnapshot snapshot = CURRENT_SNAPSHOT.get();
        if (snapshot != null && snapshot.selectedBranchId() != null) {
            return snapshot.selectedBranchId();
        }
        BranchScope scope = CURRENT_SCOPE.get();
        if (scope != null && scope.selectedBranchId() != null) {
            return scope.selectedBranchId();
        }
        return CURRENT_BRANCH.get();
    }

    /**
     * Clears the current branch ID, scope, and snapshot.
     */
    public static void clear() {
        CURRENT_BRANCH.remove();
        CURRENT_SCOPE.remove();
        CURRENT_SNAPSHOT.remove();
    }
}