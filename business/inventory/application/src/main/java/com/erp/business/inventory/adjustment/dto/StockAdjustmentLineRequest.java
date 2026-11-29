package com.erp.business.inventory.adjustment.dto;

import com.erp.business.inventory.domain.AdjustmentType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record StockAdjustmentLineRequest(

        @NotNull(message = "Item ID is required")
        @Positive(message = "Item ID must be positive")
        Long itemId,

        @NotNull(message = "Unit ID is required")
        @Positive(message = "Unit ID must be positive")
        Long unitId,

        @NotNull(message = "Adjustment type is required")
        AdjustmentType adjustmentType,

        @NotNull(message = "Quantity is required")
        @DecimalMin(value = "0.0001", message = "Quantity must be greater than zero")
        BigDecimal quantity,

        @DecimalMin(value = "0.00", message = "Unit cost must not be negative")
        BigDecimal unitCost,

        @Size(max = 255)
        String notes
) {
}

