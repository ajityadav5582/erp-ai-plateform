package com.erp.business.finance.asset.dto;

import com.erp.business.finance.domain.AssetPurchaseSource;
import com.erp.business.finance.domain.BookDepreciationMethod;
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
        LocalDate inUseDate,
        AssetPurchaseSource purchaseSource,
        Long linkedPurchaseBillId,
        Long linkedLoanId,
        BookDepreciationMethod bookDepreciationMethod,
        BigDecimal bookDepreciationRate,
        Long assetAccountId,
        Long accumulatedDepAccountId,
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
    public FixedAssetResponse(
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
        this(
                id, branchId, assetCode, name, description, pool, poolDescription,
                purchaseDate, purchaseDateNp, null, null, null, null, null, null, null, null,
                originalCost, salvageValue, openingWdv, currentWdv,
                accumulatedDepreciation, depreciationRate, usefulLifeYears,
                status, disposalDate, disposalProceeds
        );
    }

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
                a.getInUseDate(),
                a.getPurchaseSource(),
                a.getLinkedPurchaseBillId(),
                a.getLinkedLoanId(),
                a.getBookDepreciationMethod(),
                a.getBookDepreciationRate(),
                a.getAssetAccountId(),
                a.getAccumulatedDepAccountId(),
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

