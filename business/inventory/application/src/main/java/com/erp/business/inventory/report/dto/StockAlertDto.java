package com.erp.business.inventory.report.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Low-stock or negative-stock balance alert scoped to tenant, company, and branch.
 */
public record StockAlertDto(
        Long itemId,
        String sku,
        String itemName,
        Long warehouseId,
        String warehouseCode,
        String warehouseName,
        Long branchId,
        Long unitId,
        String unitCode,
        BigDecimal onHandQty,
        BigDecimal reservedQty,
        BigDecimal availableQty,
        BigDecimal minStockLevel,
        BigDecimal reorderLevel,
        BigDecimal reorderQuantity,
        Boolean negativeStockAllowed,
        Instant lastMovementAt,
        String alertType
) {
    public static final String ALERT_NEGATIVE_STOCK = "NEGATIVE_STOCK";
    public static final String ALERT_OUT_OF_STOCK = "OUT_OF_STOCK";
    public static final String ALERT_BELOW_MIN = "BELOW_MIN";
    public static final String ALERT_LOW_STOCK = "LOW_STOCK";

    public StockAlertDto(
            Long itemId,
            String sku,
            String itemName,
            Long warehouseId,
            String warehouseCode,
            String warehouseName,
            Long branchId,
            Long unitId,
            String unitCode,
            BigDecimal onHandQty,
            BigDecimal reservedQty,
            BigDecimal minStockLevel,
            BigDecimal reorderLevel,
            BigDecimal reorderQuantity,
            Boolean negativeStockAllowed,
            Instant lastMovementAt) {
        this(
                itemId,
                sku,
                itemName,
                warehouseId,
                warehouseCode,
                warehouseName,
                branchId,
                unitId,
                unitCode,
                nz(onHandQty),
                nz(reservedQty),
                nz(onHandQty).subtract(nz(reservedQty)),
                minStockLevel,
                reorderLevel,
                reorderQuantity,
                Boolean.TRUE.equals(negativeStockAllowed),
                lastMovementAt,
                resolveAlertType(nz(onHandQty), minStockLevel)
        );
    }

    private static BigDecimal nz(BigDecimal val) {
        return val != null ? val : BigDecimal.ZERO;
    }

    private static String resolveAlertType(BigDecimal onHand, BigDecimal minStockLevel) {
        if (onHand.signum() < 0) {
            return ALERT_NEGATIVE_STOCK;
        }
        return ALERT_LOW_STOCK;
    }
}
