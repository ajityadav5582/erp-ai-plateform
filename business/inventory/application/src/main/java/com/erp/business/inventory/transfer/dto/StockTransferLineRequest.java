package com.erp.business.inventory.transfer.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record StockTransferLineRequest(
        @NotNull(message = "Item ID is required")
        Long itemId,
        Long uomId,
        String uomCode,
        @NotNull(message = "Requested quantity is required")
        @DecimalMin(value = "0.0001", message = "Quantity must be greater than zero")
        BigDecimal requestedQuantity,
        BigDecimal unitCost,
        String notes
) {}

