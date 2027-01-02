package com.erp.business.inventory.interfaces.batch;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Outbound request to allocate FEFO batches or sellable serial numbers for an item line.
 *
 * <p>{@code warehouseId} is optional and identifies the warehouse the stock is physically
 * leaving from. When present and {@code branchId} is absent, the batch service resolves the
 * branch from that warehouse: {@code item_batches} rows are per-branch, while the stock ledger
 * is per-warehouse, so the warehouse is the authoritative location for a batch row.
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
        Long salesInvoiceId,
        Long warehouseId
) {

    /**
     * Backwards-compatible constructor for callers that do not know the warehouse
     * (for example a sales invoice, which has no warehouse on the document).
     */
    public OutboundLotRequest(Long tenantId,
                              Long companyId,
                              Long branchId,
                              Long itemId,
                              BigDecimal quantity,
                              String requestedBatchNumber,
                              List<String> requestedSerialNumbers,
                              LocalDate documentDate,
                              Long salesInvoiceId) {
        this(tenantId, companyId, branchId, itemId, quantity, requestedBatchNumber,
                requestedSerialNumbers, documentDate, salesInvoiceId, null);
    }
}