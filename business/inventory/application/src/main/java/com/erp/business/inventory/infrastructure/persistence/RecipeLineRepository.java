package com.erp.business.inventory.infrastructure.persistence;

import com.erp.business.inventory.domain.RecipeLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RecipeLineRepository extends JpaRepository<RecipeLine, Long> {

    List<RecipeLine> findByTenantIdAndCompanyIdAndRecipeIdOrderBySortOrderAscLineNumberAsc(
            Long tenantId, Long companyId, Long recipeId);

    boolean existsByTenantIdAndCompanyIdAndIngredientItemId(
            Long tenantId, Long companyId, Long ingredientItemId);
}
