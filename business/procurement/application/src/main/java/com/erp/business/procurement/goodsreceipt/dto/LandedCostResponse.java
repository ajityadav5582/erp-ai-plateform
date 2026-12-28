package com.erp.business.procurement.goodsreceipt.dto;

import java.math.BigDecimal;
import java.util.List;

public record LandedCostResponse(
        Long goodsReceiptId,
        String grnNumber,
        BigDecimal totalLandedCostAllocated,
        List<LandedCostDetailResponse> expenses,
        List<GoodsReceiptLineCostSummary> allocatedLines
) {
    public record LandedCostDetailResponse(
            Long id,
            String chargeType,
            BigDecimal amount,
            String vendorName,
            String referenceNumber,
            String description
    ) {}

    public record GoodsReceiptLineCostSummary(
            Long lineId,
            Integer lineNumber,
            String itemCode,
            String itemName,
            BigDecimal quantity,
            BigDecimal originalUnitPrice,
            BigDecimal landedCostAllocated,
            BigDecimal effectiveUnitCost,
            BigDecimal volumeCbm,
            BigDecimal weightKg,
            BigDecimal customsDuty
    ) {
        public GoodsReceiptLineCostSummary(
                Long lineId,
                Integer lineNumber,
                String itemCode,
                String itemName,
                BigDecimal quantity,
                BigDecimal originalUnitPrice,
                BigDecimal landedCostAllocated,
                BigDecimal effectiveUnitCost
        ) {
            this(lineId, lineNumber, itemCode, itemName, quantity, originalUnitPrice,
                    landedCostAllocated, effectiveUnitCost, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }
    }
}

