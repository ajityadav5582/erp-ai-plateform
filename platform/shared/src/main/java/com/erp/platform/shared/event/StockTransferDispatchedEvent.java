package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Emitted when an inter-branch stock transfer is dispatched from the source warehouse.
 * Used by Finance module under perpetual inventory accounting to post:
 * Dr. Inventory In-Transit (1045), Cr. Source Inventory Asset (1040).
 */
public record StockTransferDispatchedEvent(
        Long tenantId,
        Long companyId,
        Long fiscalYearId,
        Long transferId,
        String transferNumber,
        LocalDate transferDate,
        Long sourceWarehouseId,
        Long sourceBranchId,
        Long destinationWarehouseId,
        Long destinationBranchId,
        BigDecimal totalTransferCost,
        List<StockTransferLineDetail> lines
) {
    public StockTransferDispatchedEvent(
            Long tenantId,
            Long companyId,
            Long transferId,
            String transferNumber,
            LocalDate transferDate,
            Long sourceWarehouseId,
            Long sourceBranchId,
            Long destinationWarehouseId,
            Long destinationBranchId,
            BigDecimal totalTransferCost,
            List<StockTransferLineDetail> lines
    ) {
        this(tenantId, companyId, null, transferId, transferNumber, transferDate,
                sourceWarehouseId, sourceBranchId, destinationWarehouseId, destinationBranchId,
                totalTransferCost, lines);
    }
    public record StockTransferLineDetail(
            Long itemId,
            String itemCode,
            BigDecimal quantity,
            BigDecimal unitCost,
            BigDecimal lineTotal
    ) {}
}

