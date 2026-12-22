package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Emitted when an inter-branch stock transfer is received at the destination warehouse.
 * Used by Finance module to post:
 * Dr. Destination Inventory Asset (1040), Cr. Inventory In-Transit (1045).
 */
public record StockTransferReceivedEvent(
        Long tenantId,
        Long companyId,
        Long fiscalYearId,
        Long transferId,
        String transferNumber,
        LocalDate receiptDate,
        Long sourceWarehouseId,
        Long sourceBranchId,
        Long destinationWarehouseId,
        Long destinationBranchId,
        BigDecimal totalTransferCost,
        List<StockTransferLineDetail> lines
) {
    public StockTransferReceivedEvent(
            Long tenantId,
            Long companyId,
            Long transferId,
            String transferNumber,
            LocalDate receiptDate,
            Long sourceWarehouseId,
            Long sourceBranchId,
            Long destinationWarehouseId,
            Long destinationBranchId,
            BigDecimal totalTransferCost,
            List<StockTransferLineDetail> lines
    ) {
        this(tenantId, companyId, null, transferId, transferNumber, receiptDate,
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

