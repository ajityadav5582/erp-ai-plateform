package com.erp.business.inventory.interfaces.batch;

import java.time.LocalDate;

/**
 * Snapshot of allocated batch/expiry or serial/warranty details frozen onto a sales document line.
 */
public record OutboundLotAllocation(
        String batchNumber,
        LocalDate expiryDate,
        String serialNumber,
        LocalDate warrantyUntil
) {
    public static OutboundLotAllocation empty() {
        return new OutboundLotAllocation(null, null, null, null);
    }
}
