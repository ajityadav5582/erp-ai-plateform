package com.erp.business.inventory.interfaces.stock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Public contract for posting stock adjustments, consumed by other modules
 * without coupling to Inventory's internals.
 */
public interface StockAdjustmentPort {

    /**
     * Validates, creates and posts a stock adjustment, returning the posted
     * adjustment id.
     */
    Long createAndPostAdjustment(Long tenantId, Long companyId, AdjustmentRequest request);

    /**
     * A stock adjustment request.
     *
     * @param warehouseId    the warehouse the adjustment is posted in
     * @param fiscalYearId   the active fiscal year, when known
     * @param adjustmentDate when the adjustment occurred
     * @param reason         reason code, or null for the default stock-take discrepancy
     * @param notes          optional free text
     * @param lines          the adjustment lines; at least one
     */
    record AdjustmentRequest(
            Long warehouseId,
            Long fiscalYearId,
            LocalDate adjustmentDate,
            String reason,
            String notes,
            List<AdjustmentLine> lines
    ) {
    }

    /**
     * One line of a stock adjustment.
     *
     * @param itemId          the item being adjusted
     * @param adjustmentType  "INCREASE" or "DECREASE"
     * @param quantity        the quantity to adjust, always positive
     * @param unitCost        the unit cost, or null to use the item's purchase price
     * @param notes           optional per-line free text
     */
    record AdjustmentLine(
            Long itemId,
            String adjustmentType,
            BigDecimal quantity,
            BigDecimal unitCost,
            String notes
    ) {
    }
}