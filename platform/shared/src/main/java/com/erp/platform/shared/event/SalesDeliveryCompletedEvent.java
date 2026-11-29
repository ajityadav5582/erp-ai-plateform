package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Domain event published when a sales delivery is confirmed and dispatched from a warehouse.
 * Used by Finance module under perpetual inventory accounting (NAS 2 / NFRS) to post:
 * Dr. Cost of Goods Sold (COGS), Cr. Inventory Asset.
 */
public record SalesDeliveryCompletedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long deliveryId,
        String deliveryNumber,
        LocalDate deliveryDate,
        Long salesOrderId,
        String soNumber,
        Long customerId,
        String customerName,
        BigDecimal totalCogsCost
) {
    public SalesDeliveryCompletedEvent(
            Long tenantId,
            Long companyId,
            Long deliveryId,
            String deliveryNumber,
            LocalDate deliveryDate,
            Long salesOrderId,
            String soNumber,
            Long customerId,
            String customerName,
            BigDecimal totalCogsCost
    ) {
        this(tenantId, companyId, null, deliveryId, deliveryNumber, deliveryDate,
                salesOrderId, soNumber, customerId, customerName, totalCogsCost);
    }
}
