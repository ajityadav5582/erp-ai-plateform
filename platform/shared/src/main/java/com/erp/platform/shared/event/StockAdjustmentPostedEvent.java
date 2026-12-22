package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Emitted when a physical stock adjustment is posted in inventory.
 * Used by the finance/accounting module to debit/credit Inventory Asset vs Stock Shrinkage/Gain Expense.
 */
public record StockAdjustmentPostedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        Long adjustmentId,
        String adjustmentNumber,
        LocalDate adjustmentDate,
        Long warehouseId,
        String warehouseName,
        String adjustmentType, // "INCREASE" or "DECREASE"
        BigDecimal totalCost,
        String reason,
        Instant postedAt,
        String postedBy,
        List<StockAdjustmentLineDetail> lines
) {
    public StockAdjustmentPostedEvent(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long adjustmentId,
            String adjustmentNumber,
            LocalDate adjustmentDate,
            Long warehouseId,
            String warehouseName,
            String adjustmentType,
            BigDecimal totalCost,
            String reason,
            Instant postedAt,
            String postedBy,
            List<StockAdjustmentLineDetail> lines
    ) {
        this(tenantId, companyId, branchId, null, adjustmentId, adjustmentNumber, adjustmentDate,
                warehouseId, warehouseName, adjustmentType, totalCost, reason, postedAt, postedBy, lines);
    }

    public StockAdjustmentPostedEvent(
            Long tenantId,
            Long companyId,
            Long adjustmentId,
            String adjustmentNumber,
            LocalDate adjustmentDate,
            Long warehouseId,
            String warehouseName,
            String adjustmentType,
            BigDecimal totalCost,
            String reason,
            Instant postedAt,
            String postedBy,
            List<StockAdjustmentLineDetail> lines
    ) {
        this(tenantId, companyId, null, null, adjustmentId, adjustmentNumber, adjustmentDate,
                warehouseId, warehouseName, adjustmentType, totalCost, reason, postedAt, postedBy, lines);
    }

    public record StockAdjustmentLineDetail(
            Long itemId,
            String itemCode,
            String itemName,
            String adjustmentType,
            BigDecimal quantity,
            BigDecimal unitCost,
            BigDecimal lineTotal
    ) {}
}
