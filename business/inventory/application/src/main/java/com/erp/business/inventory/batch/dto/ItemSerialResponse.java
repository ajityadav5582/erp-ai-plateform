package com.erp.business.inventory.batch.dto;

import com.erp.business.inventory.domain.ItemSerialStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ItemSerialResponse(
        Long id,
        Long itemId,
        String itemCode,
        String itemName,
        Long branchId,
        String serialNumber,
        ItemSerialStatus status,
        BigDecimal unitCost,
        Long purchaseInvoiceId,
        Long salesInvoiceId,
        LocalDate soldAt,
        LocalDate warrantyUntil
) {
}
