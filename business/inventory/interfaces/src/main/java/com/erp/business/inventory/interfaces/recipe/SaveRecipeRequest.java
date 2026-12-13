package com.erp.business.inventory.interfaces.recipe;

import java.math.BigDecimal;
import java.util.List;

/**
 * Command payload for creating or updating the active recipe for a finished item.
 */
public record SaveRecipeRequest(
        Long finishedItemId,
        String code,
        String name,
        BigDecimal yieldQty,
        Long yieldUomId,
        String notes,
        List<Line> lines
) {
    public SaveRecipeRequest {
        lines = lines != null ? List.copyOf(lines) : List.of();
    }

    public record Line(
            Long ingredientItemId,
            BigDecimal netQty,
            Long uomId,
            BigDecimal wastagePct,
            Integer sortOrder,
            String notes
    ) {
    }
}
