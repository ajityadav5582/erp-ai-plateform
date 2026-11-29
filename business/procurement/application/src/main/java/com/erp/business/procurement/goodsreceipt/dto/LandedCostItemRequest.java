package com.erp.business.procurement.goodsreceipt.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record LandedCostItemRequest(
        @NotBlank(message = "Charge type is required (e.g. FREIGHT, CUSTOMS, INSURANCE)")
        String chargeType,

        @NotNull(message = "Amount is required")
        @Positive(message = "Amount must be positive")
        BigDecimal amount,

        Long vendorId,
        String vendorName,
        String referenceNumber,
        String description
) {
}

