package com.erp.business.procurement.goodsreceipt.dto;

import com.erp.business.procurement.goodsreceipt.domain.LandedCostAllocationMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public record AllocateLandedCostRequest(
        @NotNull(message = "Allocation method is required (BY_AMOUNT, BY_QUANTITY, BY_VOLUME, or BY_WEIGHT)")
        LandedCostAllocationMethod allocationMethod,

        @NotEmpty(message = "At least one landed cost item is required")
        @Valid
        List<LandedCostItemRequest> expenses,

        @Valid
        List<LineDimensionOverride> lineDimensions
) {
    public AllocateLandedCostRequest(
            LandedCostAllocationMethod allocationMethod,
            List<LandedCostItemRequest> expenses
    ) {
        this(allocationMethod, expenses, null);
    }

    public record LineDimensionOverride(
            Long goodsReceiptLineId,
            Integer lineNumber,
            @DecimalMin(value = "0", message = "Volume (CBM) cannot be negative")
            BigDecimal volumeCbm,
            @DecimalMin(value = "0", message = "Weight (kg) cannot be negative")
            BigDecimal weightKg
    ) {}
}

