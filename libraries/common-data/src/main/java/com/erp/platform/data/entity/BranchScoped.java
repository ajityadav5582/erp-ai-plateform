package com.erp.platform.data.entity;

/**
 * Declarative marker for entities that participate in branch-level data
 * isolation.
 *
 * <p>Each branch-capable entity declares exactly one {@link BranchScopeType},
 * which is the single source of truth for how the shared
 * {@code BranchScopeGuard} and the repository layer filter and validate the
 * entity. Services never re-decide branch behaviour per module; they read the
 * scope from the entity.
 *
 * <p>Entities that are not branch-capable (for example tenant-wide
 * configuration) do not implement this interface.
 *
 * @since 1.0.0
 */
public interface BranchScoped {

    /**
     * The branch isolation scope of this entity.
     *
     * @return the declared scope
     */
    BranchScopeType branchScopeType();
}