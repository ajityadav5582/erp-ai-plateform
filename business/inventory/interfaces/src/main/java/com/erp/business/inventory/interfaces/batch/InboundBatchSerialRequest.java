package com.erp.business.inventory.interfaces.batch;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Inbound receipt of batch and/or serial metadata for an opt-in tracked item.
 *
 * <p>{@code warehouseId} is optional and identifies the warehouse the goods were received
 * into. When present and {@code branchId} is absent, the batch service resolves the branch
 * from that warehouse so the batch row is stored under the branch that physically holds the
 * stock, rather than under a nullable document branch.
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
        Long purchaseInvoiceId,
        Long warehouseId
) {

    /**
     * Backwards-compatible constructor for callers that do not know the warehouse.
     */
    public InboundBatchSerialRequest(Long tenantId,
                                     Long companyId,
                                     Long branchId,
                                     Long itemId,
                                     BigDecimal quantity,
                                     BigDecimal unitCost,
                                     String batchNumber,
                                     LocalDate manufacturedDate,
                                     LocalDate expiryDate,
                                     List<String> serialNumbers,
                                     Long purchaseInvoiceId) {
        this(tenantId, companyId, branchId, itemId, quantity, unitCost, batchNumber,
                manufacturedDate, expiryDate, serialNumbers, purchaseInvoiceId, null);
    }
}