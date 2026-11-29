package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Domain event published when landed costs (customs duty, freight, clearance charges, demurrage)
 * are allocated to a Goods Receipt Note (GRN) under NAS 2 (Inventories).
 * Used by the Finance module to auto-post:
 * Dr. Inventory Asset (1040/1050)
 * Cr. Landed Cost Clearing / Accounts Payable (2010/2030)
 */
public record GoodsReceiptLandedCostAllocatedEvent(
        Long tenantId,
        Long companyId,
        Long goodsReceiptId,
        String receiptNumber,
        LocalDate allocationDate,
        BigDecimal totalLandedCost,
        String allocationMethod,
        List<LandedCostCharge> charges
) {
    public record LandedCostCharge(
            String chargeType,
            BigDecimal amount,
            Long vendorId,
            String vendorName,
            String referenceNumber,
            String description
    ) {}
}

