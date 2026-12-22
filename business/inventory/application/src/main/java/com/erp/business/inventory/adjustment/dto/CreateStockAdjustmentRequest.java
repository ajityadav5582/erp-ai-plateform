package com.erp.business.inventory.adjustment.dto;

import com.erp.business.inventory.domain.StockAdjustmentReason;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record CreateStockAdjustmentRequest(

        @NotNull(message = "Warehouse ID is required")
        @Positive(message = "Warehouse ID must be positive")
        Long warehouseId,

        @NotNull(message = "Adjustment date is required")
        LocalDate adjustmentDate,

        @NotNull(message = "Reason is required")
        StockAdjustmentReason reason,

        @Size(max = 2000)
        String notes,

        @NotEmpty(message = "At least one adjustment line is required")
        @Valid
        List<StockAdjustmentLineRequest> lines,

        Long fiscalYearId
) {
    public CreateStockAdjustmentRequest(
            Long warehouseId,
            LocalDate adjustmentDate,
            StockAdjustmentReason reason,
            String notes,
            List<StockAdjustmentLineRequest> lines
    ) {
        this(warehouseId, adjustmentDate, reason, notes, lines, null);
    }
}

