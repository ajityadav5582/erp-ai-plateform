package com.erp.business.inventory.batch.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ItemBatchResponse(
        Long id,
        Long itemId,
        String itemCode,
        String itemName,
        Long branchId,
        String batchNumber,
        LocalDate manufacturedDate,
        LocalDate expiryDate,
        BigDecimal quantityOnHand,
        BigDecimal unitCost,
        BigDecimal costValue,
        String expiryStatus,
        Long daysRemaining
) {
}
