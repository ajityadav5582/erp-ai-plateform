package com.erp.business.procurement.goodsreceipt.dto;

import com.erp.business.procurement.goodsreceipt.domain.LandedCostAllocationMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record AllocateLandedCostRequest(
        @NotNull(message = "Allocation method is required (BY_AMOUNT or BY_QUANTITY)")
        LandedCostAllocationMethod allocationMethod,

        @NotEmpty(message = "At least one landed cost item is required")
        @Valid
        List<LandedCostItemRequest> expenses
) {
}

