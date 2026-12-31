package com.erp.business.inventory.interfaces.stock;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One line of a stock movement batch: a single item landing in (or leaving) a
 * warehouse with optional WAC unit cost, batch number, and expiry date.
 */
public record StockMovementLineRequest(
        @NotNull(message = "Warehouse is required") Long warehouseId,
        @NotNull(message = "Item is required") Long itemId,
        @NotBlank(message = "Unit of measure code is required") String uomCode,
        @NotNull(message = "Quantity is required") BigDecimal quantity,
        BigDecimal unitCost,
        String batchNumber,
        LocalDate expiryDate,
        BigDecimal freeQty,
        LocalDate manufacturedDate
) {
    public StockMovementLineRequest(Long warehouseId, Long itemId, String uomCode, BigDecimal quantity) {
        this(warehouseId, itemId, uomCode, quantity, null, null, null, BigDecimal.ZERO, null);
    }

    public StockMovementLineRequest(Long warehouseId, Long itemId, String uomCode, BigDecimal quantity,
                                    BigDecimal unitCost, String batchNumber, LocalDate expiryDate) {
        this(warehouseId, itemId, uomCode, quantity, unitCost, batchNumber, expiryDate, BigDecimal.ZERO, null);
    }

    public BigDecimal effectiveFreeQty() {
        return freeQty != null ? freeQty : BigDecimal.ZERO;
    }
}
