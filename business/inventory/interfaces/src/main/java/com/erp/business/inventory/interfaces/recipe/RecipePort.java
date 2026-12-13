package com.erp.business.inventory.interfaces.recipe;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Public cross-module port for recipe lookup, maintenance, and ingredient BOM explosion.
 */
public interface RecipePort {

    Optional<RecipeDto> findActiveByFinishedItemId(Long tenantId, Long companyId, Long finishedItemId);

    boolean existsByTenantIdAndCompanyIdAndFinishedItemId(Long tenantId, Long companyId, Long finishedItemId);

    RecipeDto saveRecipe(Long tenantId, Long companyId, SaveRecipeRequest request, String actor);

    void deactivateRecipe(Long tenantId, Long companyId, Long finishedItemId, String actor);

    List<ExplodedIngredientDto> explodeForSale(Long tenantId, Long companyId, Long finishedItemId, BigDecimal soldQty);
}
