package com.erp.business.finance.asset.dto;

import com.erp.business.finance.domain.DepreciationPool;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateFixedAssetRequest(
        @NotBlank(message = "Asset code is required")
        @Size(max = 50)
        String assetCode,

        @NotBlank(message = "Asset name is required")
        @Size(max = 255)
        String name,

        String description,

        @NotNull(message = "Depreciation pool (Block A-E) is required")
        DepreciationPool pool,

        @NotNull(message = "Purchase date is required")
        LocalDate purchaseDate,

        @NotNull(message = "Original cost is required")
        @Positive(message = "Original cost must be positive")
        BigDecimal originalCost,

        BigDecimal salvageValue,

        Integer usefulLifeYears,

        Long branchId
) {}

