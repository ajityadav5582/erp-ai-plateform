package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Emitted when a Purchase Invoice is approved or posted.
 * Used by the finance/accounting module to record Inventory/Expense debit, Input VAT debit,
 * TDS Payable credit, and Accounts Payable credit.
 */
public record PurchaseInvoicePostedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        Long invoiceId,
        String invoiceNumber,
        LocalDate invoiceDate,
        Long supplierId,
        String supplierCode,
        String supplierName,
        String supplierTaxId,
        BigDecimal subtotalAmount,
        BigDecimal taxableAmount,
        BigDecimal nonTaxableAmount,
        BigDecimal vatAmount,
        BigDecimal tdsAmount,
        BigDecimal netPayableAmount,
        BigDecimal totalAmount,
        String invoiceType,
        Instant postedAt,
        String postedBy,
        List<PurchaseInvoiceLineDetail> lines,
        BigDecimal claimableExciseAmount,
        BigDecimal nonClaimableExciseAmount
) {
    public PurchaseInvoicePostedEvent(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            Long invoiceId,
            String invoiceNumber,
            LocalDate invoiceDate,
            Long supplierId,
            String supplierCode,
            String supplierName,
            String supplierTaxId,
            BigDecimal subtotalAmount,
            BigDecimal taxableAmount,
            BigDecimal nonTaxableAmount,
            BigDecimal vatAmount,
            BigDecimal tdsAmount,
            BigDecimal netPayableAmount,
            BigDecimal totalAmount,
            String invoiceType,
            Instant postedAt,
            String postedBy,
            List<PurchaseInvoiceLineDetail> lines
    ) {
        this(tenantId, companyId, branchId, fiscalYearId, invoiceId, invoiceNumber, invoiceDate, supplierId,
                supplierCode, supplierName, supplierTaxId, subtotalAmount, taxableAmount, nonTaxableAmount,
                vatAmount, tdsAmount, netPayableAmount, totalAmount, invoiceType, postedAt, postedBy, lines,
                BigDecimal.ZERO, BigDecimal.ZERO);
    }

    /**
     * Backwards-compatible constructor for callers without branchId and fiscalYearId.
     */
    public PurchaseInvoicePostedEvent(
            Long tenantId,
            Long companyId,
            Long invoiceId,
            String invoiceNumber,
            LocalDate invoiceDate,
            Long supplierId,
            String supplierCode,
            String supplierName,
            String supplierTaxId,
            BigDecimal subtotalAmount,
            BigDecimal taxableAmount,
            BigDecimal nonTaxableAmount,
            BigDecimal vatAmount,
            BigDecimal tdsAmount,
            BigDecimal netPayableAmount,
            BigDecimal totalAmount,
            String invoiceType,
            Instant postedAt,
            String postedBy,
            List<PurchaseInvoiceLineDetail> lines
    ) {
        this(tenantId, companyId, null, null, invoiceId, invoiceNumber, invoiceDate, supplierId, supplierCode,
                supplierName, supplierTaxId, subtotalAmount, taxableAmount, nonTaxableAmount, vatAmount,
                tdsAmount, netPayableAmount, totalAmount, invoiceType, postedAt, postedBy, lines);
    }

    /**
     * Backwards-compatible constructor for callers without fiscalYearId.
     */
    public PurchaseInvoicePostedEvent(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long invoiceId,
            String invoiceNumber,
            LocalDate invoiceDate,
            Long supplierId,
            String supplierCode,
            String supplierName,
            String supplierTaxId,
            BigDecimal subtotalAmount,
            BigDecimal taxableAmount,
            BigDecimal nonTaxableAmount,
            BigDecimal vatAmount,
            BigDecimal tdsAmount,
            BigDecimal netPayableAmount,
            BigDecimal totalAmount,
            String invoiceType,
            Instant postedAt,
            String postedBy,
            List<PurchaseInvoiceLineDetail> lines
    ) {
        this(tenantId, companyId, branchId, null, invoiceId, invoiceNumber, invoiceDate, supplierId, supplierCode,
                supplierName, supplierTaxId, subtotalAmount, taxableAmount, nonTaxableAmount, vatAmount,
                tdsAmount, netPayableAmount, totalAmount, invoiceType, postedAt, postedBy, lines);
    }

    public record PurchaseInvoiceLineDetail(
            Long itemId,
            String itemCode,
            String itemName,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal taxRate,
            BigDecimal taxAmount,
            BigDecimal lineAmount,
            BigDecimal exciseAmount,
            boolean exciseClaimBack
    ) {
        public PurchaseInvoiceLineDetail(
                Long itemId,
                String itemCode,
                String itemName,
                BigDecimal quantity,
                BigDecimal unitPrice,
                BigDecimal taxRate,
                BigDecimal taxAmount,
                BigDecimal lineAmount
        ) {
            this(itemId, itemCode, itemName, quantity, unitPrice, taxRate, taxAmount, lineAmount,
                    BigDecimal.ZERO, false);
        }
    }
}
