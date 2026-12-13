package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Emitted when a Purchase Return (Debit Note) is confirmed/posted in procurement.
 * Used by the finance/accounting module to debit Accounts Payable, credit Inventory Asset and Input VAT.
 */
public record PurchaseReturnPostedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        Long returnId,
        String debitNoteNumber,
        Long purchaseInvoiceId,
        String invoiceNumber,
        LocalDate returnDate,
        Long supplierId,
        String supplierCode,
        String supplierName,
        BigDecimal taxableAmount,
        BigDecimal nonTaxableAmount,
        BigDecimal vatAmount,
        BigDecimal totalAmount,
        String reason,
        Instant postedAt,
        String postedBy
) {
    public PurchaseReturnPostedEvent(
            Long tenantId,
            Long companyId,
            Long returnId,
            String debitNoteNumber,
            Long purchaseInvoiceId,
            String invoiceNumber,
            LocalDate returnDate,
            Long supplierId,
            String supplierCode,
            String supplierName,
            BigDecimal taxableAmount,
            BigDecimal nonTaxableAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount,
            String reason,
            Instant postedAt,
            String postedBy
    ) {
        this(tenantId, companyId, null, null, returnId, debitNoteNumber, purchaseInvoiceId, invoiceNumber,
                returnDate, supplierId, supplierCode, supplierName, taxableAmount, nonTaxableAmount,
                vatAmount, totalAmount, reason, postedAt, postedBy);
    }

    public PurchaseReturnPostedEvent(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long returnId,
            String debitNoteNumber,
            Long purchaseInvoiceId,
            String invoiceNumber,
            LocalDate returnDate,
            Long supplierId,
            String supplierCode,
            String supplierName,
            BigDecimal taxableAmount,
            BigDecimal nonTaxableAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount,
            String reason,
            Instant postedAt,
            String postedBy
    ) {
        this(tenantId, companyId, branchId, null, returnId, debitNoteNumber, purchaseInvoiceId, invoiceNumber,
                returnDate, supplierId, supplierCode, supplierName, taxableAmount, nonTaxableAmount,
                vatAmount, totalAmount, reason, postedAt, postedBy);
    }
}
