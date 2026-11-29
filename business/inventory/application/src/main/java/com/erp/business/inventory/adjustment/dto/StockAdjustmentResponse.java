package com.erp.business.inventory.adjustment.dto;

import com.erp.business.inventory.domain.StockAdjustmentReason;
import com.erp.business.inventory.domain.StockAdjustmentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record StockAdjustmentResponse(
        Long id,
        Long tenantId,
        Long companyId,
        String adjustmentNumber,
        Long warehouseId,
        String warehouseCode,
        String warehouseName,
        LocalDate adjustmentDate,
        StockAdjustmentReason reason,
        StockAdjustmentStatus status,
        BigDecimal totalCost,
        String notes,
        Instant postedAt,
        String postedBy,
        Instant cancelledAt,
        String cancelledBy,
        List<StockAdjustmentLineResponse> lines,
        Integer version
) {
}

