package com.erp.business.inventory.interfaces.recipe;

import java.math.BigDecimal;

/**
 * Immutable DTO representing a single ingredient requirement line in a recipe.
 */
public record RecipeLineDto(
        Long id,
        Integer lineNumber,
        Long ingredientItemId,
        String ingredientItemSku,
        String ingredientItemName,
        BigDecimal netQty,
        Long uomId,
        String uomCode,
        String uomName,
        BigDecimal wastagePct,
        Integer sortOrder,
        String notes
) {
}
