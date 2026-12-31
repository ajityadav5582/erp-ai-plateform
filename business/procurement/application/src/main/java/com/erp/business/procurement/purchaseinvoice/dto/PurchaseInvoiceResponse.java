package com.erp.business.procurement.purchaseinvoice.dto;

import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceStatus;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** A supplier invoice and its lines, as returned to the client. */
public record PurchaseInvoiceResponse(
        Long id,
        String invoiceNumber,
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        PurchaseInvoiceType invoiceType,

        /** The order whose goods were billed, or null for direct invoices. */
        Long purchaseOrderId,
        String poNumber,

        /** The delivery being billed, or null for direct invoices. */
        Long goodsReceiptId,
        String grnNumber,

        LocalDate invoiceDate,
        LocalDate dueDate,
        Long supplierId,
        String supplierCode,
        String supplierName,
        String currency,
        PurchaseInvoiceStatus status,
        BigDecimal subtotalAmount,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        Boolean isTdsApplicable,
        BigDecimal tdsRate,
        BigDecimal tdsAmount,
        BigDecimal netPayableAmount,

        /** How much has been settled so far. */
        BigDecimal paidAmount,

        /** What is still owed: total minus paid. The accounts payable figure. */
        BigDecimal balanceAmount,

        String notes,
        String cancellationReason,
        Instant createdAt,
        List<Line> lines,
        Boolean isImport,
        String customsDeclarationNo,
        LocalDate customsDeclarationDate,
        String customsDeclarationDateNp
) {
    public PurchaseInvoiceResponse(
            Long id, String invoiceNumber, Long tenantId, Long companyId, Long branchId, Long fiscalYearId,
            PurchaseInvoiceType invoiceType, Long purchaseOrderId, String poNumber,
            Long goodsReceiptId, String grnNumber, LocalDate invoiceDate, LocalDate dueDate,
            Long supplierId, String supplierCode, String supplierName, String currency,
            PurchaseInvoiceStatus status, BigDecimal subtotalAmount, BigDecimal taxAmount,
            BigDecimal totalAmount, Boolean isTdsApplicable, BigDecimal tdsRate, BigDecimal tdsAmount,
            BigDecimal netPayableAmount, BigDecimal paidAmount, BigDecimal balanceAmount,
            String notes, String cancellationReason, Instant createdAt, List<Line> lines
    ) {
        this(id, invoiceNumber, tenantId, companyId, branchId, fiscalYearId, invoiceType,
                purchaseOrderId, poNumber, goodsReceiptId, grnNumber, invoiceDate, dueDate,
                supplierId, supplierCode, supplierName, currency, status, subtotalAmount, taxAmount,
                totalAmount, isTdsApplicable, tdsRate, tdsAmount, netPayableAmount, paidAmount,
                balanceAmount, notes, cancellationReason, createdAt, lines,
                false, null, null, null);
    }

    public record Line(
            Long id,
            Integer lineNumber,
            Long goodsReceiptLineId,
            Long itemId,
            String itemCode,
            String itemName,
            String uomCode,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal discountPercentage,
            BigDecimal taxRate,
            BigDecimal lineAmount,
            BigDecimal lineTaxAmount,
            BigDecimal exciseAmount,
            Boolean exciseClaimBack,
            String description,
            BigDecimal customsValue,
            BigDecimal customsDuty,
            BigDecimal volumeCbm,
            BigDecimal weightKg,
            BigDecimal freeQty,
            String batchNumber,
            LocalDate manufacturedDate,
            LocalDate expiryDate
    ) {
        public Line(
                Long id,
                Integer lineNumber,
                Long goodsReceiptLineId,
                Long itemId,
                String itemCode,
                String itemName,
                String uomCode,
                BigDecimal quantity,
                BigDecimal unitPrice,
                BigDecimal discountPercentage,
                BigDecimal taxRate,
                BigDecimal lineAmount,
                BigDecimal lineTaxAmount,
                BigDecimal exciseAmount,
                Boolean exciseClaimBack,
                String description,
                BigDecimal customsValue,
                BigDecimal customsDuty,
                BigDecimal volumeCbm,
                BigDecimal weightKg
        ) {
            this(id, lineNumber, goodsReceiptLineId, itemId, itemCode, itemName, uomCode,
                    quantity, unitPrice, discountPercentage, taxRate, lineAmount, lineTaxAmount,
                    exciseAmount, exciseClaimBack, description, customsValue, customsDuty, volumeCbm, weightKg,
                    BigDecimal.ZERO, null, null, null);
        }

        public Line(
                Long id,
                Integer lineNumber,
                Long goodsReceiptLineId,
                Long itemId,
                String itemCode,
                String itemName,
                String uomCode,
                BigDecimal quantity,
                BigDecimal unitPrice,
                BigDecimal discountPercentage,
                BigDecimal taxRate,
                BigDecimal lineAmount,
                BigDecimal lineTaxAmount,
                BigDecimal exciseAmount,
                Boolean exciseClaimBack,
                String description
        ) {
            this(id, lineNumber, goodsReceiptLineId, itemId, itemCode, itemName, uomCode,
                    quantity, unitPrice, discountPercentage, taxRate, lineAmount, lineTaxAmount,
                    exciseAmount, exciseClaimBack, description, null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, null, null, null);
        }

        public Line(
                Long id,
                Integer lineNumber,
                Long goodsReceiptLineId,
                Long itemId,
                String itemCode,
                String itemName,
                String uomCode,
                BigDecimal quantity,
                BigDecimal unitPrice,
                BigDecimal discountPercentage,
                BigDecimal taxRate,
                BigDecimal lineAmount,
                BigDecimal lineTaxAmount,
                String description
        ) {
            this(id, lineNumber, goodsReceiptLineId, itemId, itemCode, itemName, uomCode,
                    quantity, unitPrice, discountPercentage, taxRate, lineAmount, lineTaxAmount,
                    BigDecimal.ZERO, false, description, null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, null, null, null);
        }
    }
}
