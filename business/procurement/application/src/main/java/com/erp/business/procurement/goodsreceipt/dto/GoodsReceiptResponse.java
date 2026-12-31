package com.erp.business.procurement.goodsreceipt.dto;

import com.erp.business.procurement.goodsreceipt.domain.GoodsReceiptStatus;
import com.erp.business.procurement.goodsreceipt.domain.StockPostStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** A goods receipt note and its lines, as returned to the client. */
public record GoodsReceiptResponse(
        Long id,
        String grnNumber,
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,

        /** The order this receipt was raised against. */
        Long purchaseOrderId,
        String poNumber,

        LocalDate receiptDate,
        Long supplierId,
        String supplierCode,
        String supplierName,
        String currency,
        GoodsReceiptStatus status,

        /**
         * Whether the stock movement has been landed in Inventory, and why not
         * when it has not. A receipt is recorded on arrival regardless; this
         * tells the operator whether the ledger caught up.
         */
        StockPostStatus stockPostStatus,
        String stockPostError,

        /** Net value of the goods received on this note. */
        BigDecimal receivedAmount,

        /**
         * Where the goods physically landed. Always resolved by the time the note is
         * posted - an explicit choice, the order's nomination, or the company default.
         */
        Long warehouseId,
        String warehouseCode,
        String warehouseName,

        String deliveryChallanNo,
        String notes,
        Instant postedAt,
        String postedBy,
        String cancellationReason,
        /** Supplier invoice number if this receipt has already been invoiced, else null. */
        String invoiceNumber,
        Instant createdAt,
        List<Line> lines,
        Boolean isImport,
        String customsDeclarationNo,
        LocalDate customsDeclarationDate,
        String customsDeclarationDateNp
) {
    public GoodsReceiptResponse(
            Long id, String grnNumber, Long tenantId, Long companyId, Long branchId, Long fiscalYearId,
            Long purchaseOrderId, String poNumber, LocalDate receiptDate, Long supplierId,
            String supplierCode, String supplierName, String currency, GoodsReceiptStatus status,
            StockPostStatus stockPostStatus, String stockPostError, BigDecimal receivedAmount,
            Long warehouseId, String warehouseCode, String warehouseName, String deliveryChallanNo,
            String notes, Instant postedAt, String postedBy, String cancellationReason,
            String invoiceNumber, Instant createdAt, List<Line> lines
    ) {
        this(id, grnNumber, tenantId, companyId, branchId, fiscalYearId, purchaseOrderId, poNumber,
                receiptDate, supplierId, supplierCode, supplierName, currency, status, stockPostStatus,
                stockPostError, receivedAmount, warehouseId, warehouseCode, warehouseName,
                deliveryChallanNo, notes, postedAt, postedBy, cancellationReason, invoiceNumber,
                createdAt, lines, false, null, null, null);
    }

    public record Line(
            Long id,
            Integer lineNumber,

            /** The order line this receipt satisfies. */
            Long purchaseOrderLineId,

            Long itemId,
            String itemCode,
            String itemName,
            String uomCode,
            Long unitId,
            BigDecimal receivedQuantity,
            BigDecimal unitPrice,
            BigDecimal lineAmount,

            /**
             * The warehouse this line's quantity landed in. Normally the note's
             * warehouse, and different from it only when one consignment was split
             * across two sites.
             */
            Long warehouseId,

            String remarks,
            BigDecimal customsValue,
            BigDecimal customsDuty,
            BigDecimal volumeCbm,
            BigDecimal weightKg,
            BigDecimal landedCostAllocated,
            BigDecimal effectiveUnitCost,
            BigDecimal freeQty,
            String batchNumber,
            LocalDate manufacturedDate,
            LocalDate expiryDate
    ) {
        public Line(
                Long id, Integer lineNumber, Long purchaseOrderLineId, Long itemId, String itemCode,
                String itemName, String uomCode, Long unitId, BigDecimal receivedQuantity,
                BigDecimal unitPrice, BigDecimal lineAmount, Long warehouseId, String remarks,
                BigDecimal customsValue, BigDecimal customsDuty, BigDecimal volumeCbm,
                BigDecimal weightKg, BigDecimal landedCostAllocated, BigDecimal effectiveUnitCost
        ) {
            this(id, lineNumber, purchaseOrderLineId, itemId, itemCode, itemName, uomCode, unitId,
                    receivedQuantity, unitPrice, lineAmount, warehouseId, remarks,
                    customsValue, customsDuty, volumeCbm, weightKg, landedCostAllocated, effectiveUnitCost,
                    BigDecimal.ZERO, null, null, null);
        }

        public Line(
                Long id, Integer lineNumber, Long purchaseOrderLineId, Long itemId, String itemCode,
                String itemName, String uomCode, Long unitId, BigDecimal receivedQuantity,
                BigDecimal unitPrice, BigDecimal lineAmount, Long warehouseId, String remarks
        ) {
            this(id, lineNumber, purchaseOrderLineId, itemId, itemCode, itemName, uomCode, unitId,
                    receivedQuantity, unitPrice, lineAmount, warehouseId, remarks,
                    null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, unitPrice,
                    BigDecimal.ZERO, null, null, null);
        }
    }
}
