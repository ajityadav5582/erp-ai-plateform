package com.erp.business.inventory.transfer.dto;

import java.math.BigDecimal;

public record StockTransferLineResponse(
        Long id,
        Integer lineNumber,
        Long itemId,
        String itemSku,
        String itemName,
        Long uomId,
        String uomCode,
        BigDecimal requestedQuantity,
        BigDecimal dispatchedQuantity,
        BigDecimal receivedQuantity,
        BigDecimal unitCost,
        String notes
) {}

