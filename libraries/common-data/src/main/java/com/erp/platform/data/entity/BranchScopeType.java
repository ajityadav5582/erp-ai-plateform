package com.erp.platform.data.entity;

/**
 * Classification of how an entity participates in branch-level data isolation.
 *
 * <p>Every branch-capable entity declares exactly one scope. The scope is the
 * single source of truth for how the shared {@code BranchScopeGuard} and the
 * repository layer filter and validate the entity; services never re-decide
 * branch behaviour per module.
 *
 * @since 1.0.0
 */
public enum BranchScopeType {

    /**
     * Company-level record with no {@code branch_id}. Shared across all branches
     * of the company (for example items, categories, suppliers, units, tax rates).
     */
    COMPANY_LEVEL,

    /**
     * Nullable {@code branch_id}. Reads include the selected branch plus
     * company-level rows: {@code branch_id = :branch OR branch_id IS NULL}.
     */
    BRANCH_OPTIONAL,

    /**
     * Mandatory {@code branch_id}. Writes require an authorized branch; reads
     * filter strictly by the selected branch: {@code branch_id = :branch}.
     */
    BRANCH_REQUIRED,

    /**
     * No {@code branch_id}; the branch is derived from the owning warehouse
     * ({@code warehouse.branch_id}). Stock, movements, transfers and adjustments.
     */
    WAREHOUSE_SCOPED
}