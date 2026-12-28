package com.erp.business.inventory.interfaces.batch;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Outbound request to allocate FEFO batches or sellable serial numbers for an item line.
 */
public record OutboundLotRequest(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long itemId,
        BigDecimal quantity,
        String requestedBatchNumber,
        List<String> requestedSerialNumbers,
        LocalDate documentDate,
        Long salesInvoiceId
) {
}
