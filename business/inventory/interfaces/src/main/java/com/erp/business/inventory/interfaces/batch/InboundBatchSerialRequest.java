package com.erp.business.inventory.interfaces.batch;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Inbound receipt of batch and/or serial metadata for an opt-in tracked item.
 */
public record InboundBatchSerialRequest(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long itemId,
        BigDecimal quantity,
        BigDecimal unitCost,
        String batchNumber,
        LocalDate manufacturedDate,
        LocalDate expiryDate,
        List<String> serialNumbers,
        Long purchaseInvoiceId
) {
}
