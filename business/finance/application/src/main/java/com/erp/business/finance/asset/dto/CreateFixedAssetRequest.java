package com.erp.business.finance.asset.dto;

import com.erp.business.finance.domain.AssetPurchaseSource;
import com.erp.business.finance.domain.BookDepreciationMethod;
import com.erp.business.finance.domain.DepreciationPool;
import jakarta.validation.constraints.DecimalMin;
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

        Long branchId,

        LocalDate inUseDate,

        AssetPurchaseSource purchaseSource,

        Long linkedPurchaseBillId,

        Long linkedLoanId,

        BookDepreciationMethod bookDepreciationMethod,

        @DecimalMin(value = "0.00", message = "Book depreciation rate cannot be negative")
        BigDecimal bookDepreciationRate,

        Long assetAccountId,

        Long accumulatedDepAccountId
) {
    public CreateFixedAssetRequest(
            String assetCode,
            String name,
            String description,
            DepreciationPool pool,
            LocalDate purchaseDate,
            BigDecimal originalCost,
            BigDecimal salvageValue,
            Integer usefulLifeYears,
            Long branchId
    ) {
        this(
                assetCode, name, description, pool, purchaseDate, originalCost, salvageValue, usefulLifeYears, branchId,
                purchaseDate, AssetPurchaseSource.OPENING_BALANCE, null, null, BookDepreciationMethod.WDV, null, null, null
        );
    }
}
