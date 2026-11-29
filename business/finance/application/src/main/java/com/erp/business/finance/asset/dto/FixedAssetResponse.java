package com.erp.business.finance.asset.dto;

import com.erp.business.finance.domain.DepreciationPool;
import com.erp.business.finance.domain.FixedAsset;
import com.erp.business.finance.domain.FixedAssetStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record FixedAssetResponse(
        Long id,
        Long branchId,
        String assetCode,
        String name,
        String description,
        DepreciationPool pool,
        String poolDescription,
        LocalDate purchaseDate,
        String purchaseDateNp,
        BigDecimal originalCost,
        BigDecimal salvageValue,
        BigDecimal openingWdv,
        BigDecimal currentWdv,
        BigDecimal accumulatedDepreciation,
        BigDecimal depreciationRate,
        Integer usefulLifeYears,
        FixedAssetStatus status,
        LocalDate disposalDate,
        BigDecimal disposalProceeds
) {
    public static FixedAssetResponse from(FixedAsset a) {
        return new FixedAssetResponse(
                a.getId(),
                a.getBranchId(),
                a.getAssetCode(),
                a.getName(),
                a.getDescription(),
                a.getDepreciationPool(),
                a.getDepreciationPool() != null ? a.getDepreciationPool().getDescription() : null,
                a.getPurchaseDate(),
                a.getPurchaseDateNp(),
                a.getOriginalCost(),
                a.getSalvageValue(),
                a.getOpeningWdv(),
                a.getCurrentWdv(),
                a.getAccumulatedDepreciation(),
                a.getDepreciationRate(),
                a.getUsefulLifeYears(),
                a.getStatus(),
                a.getDisposalDate(),
                a.getDisposalProceeds()
        );
    }
}

