package com.erp.business.inventory.interfaces.recipe;

import java.math.BigDecimal;

/**
 * Immutable DTO representing one exploded raw-material requirement for a sold finished item,
 * already converted into the ingredient's base inventory UOM.
 */
public record ExplodedIngredientDto(
        Long recipeId,
        Long finishedItemId,
        Long ingredientItemId,
        String ingredientItemSku,
        String ingredientItemName,
        BigDecimal quantity,
        Long baseUnitId,
        String baseUnitCode,
        BigDecimal rawRecipeQty,
        Long recipeUnitId,
        BigDecimal wastagePct
) {
}
