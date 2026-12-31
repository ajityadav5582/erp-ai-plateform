package com.erp.business.sales.delivery.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Read model for one sales-delivery line.
 */
public record SalesDeliveryLineResponse(
        Long id,
        Integer lineNumber,
        Integer salesOrderLineNumber,
        Long itemId,
        String itemCode,
        String itemName,
        String uomCode,
        BigDecimal quantity,
        String description,
        BigDecimal freeQty,
        String batchNumber,
        LocalDate expiryDate
) {
    public SalesDeliveryLineResponse(
            Long id,
            Integer lineNumber,
            Integer salesOrderLineNumber,
            Long itemId,
            String itemCode,
            String itemName,
            String uomCode,
            BigDecimal quantity,
            String description
    ) {
        this(id, lineNumber, salesOrderLineNumber, itemId, itemCode, itemName, uomCode,
                quantity, description, BigDecimal.ZERO, null, null);
    }
}
