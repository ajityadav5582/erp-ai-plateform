package com.erp.business.inventory.interfaces.recipe;

import java.math.BigDecimal;
import java.util.List;

/**
 * Immutable DTO representing a Bill of Materials / Kitchen Recipe.
 */
public record RecipeDto(
        Long id,
        Long tenantId,
        Long companyId,
        Long finishedItemId,
        String finishedItemSku,
        String finishedItemName,
        String code,
        String name,
        BigDecimal yieldQty,
        Long yieldUomId,
        String yieldUomCode,
        Integer versionNo,
        Boolean isActive,
        String notes,
        List<RecipeLineDto> lines
) {
    public RecipeDto {
        lines = lines != null ? List.copyOf(lines) : List.of();
    }
}
