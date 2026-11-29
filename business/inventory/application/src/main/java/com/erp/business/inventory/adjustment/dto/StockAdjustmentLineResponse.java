package com.erp.business.inventory.adjustment.dto;

import com.erp.business.inventory.domain.AdjustmentType;

import java.math.BigDecimal;

public record StockAdjustmentLineResponse(
        Long id,
        Long itemId,
        String itemSku,
        String itemName,
        Long unitId,
        String unitCode,
        AdjustmentType adjustmentType,
        BigDecimal quantity,
        BigDecimal unitCost,
        BigDecimal lineTotal,
        String notes
) {
}

