package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Emitted when a Sales Return (Credit Note) is finalized in sales.
 * Used by the finance/accounting module to debit Sales Revenue and Output VAT, and credit Accounts Receivable.
 */
public record SalesReturnPostedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long returnId,
        String creditNoteNumber,
        Long invoiceId,
        String invoiceNumber,
        LocalDate returnDate,
        Long customerId,
        String customerCode,
        String customerName,
        BigDecimal taxableAmount,
        BigDecimal nonTaxableAmount,
        BigDecimal vatAmount,
        BigDecimal totalAmount,
        String reason,
        Instant postedAt,
        String postedBy
) {
    public SalesReturnPostedEvent(
            Long tenantId,
            Long companyId,
            Long returnId,
            String creditNoteNumber,
            Long invoiceId,
            String invoiceNumber,
            LocalDate returnDate,
            Long customerId,
            String customerCode,
            String customerName,
            BigDecimal taxableAmount,
            BigDecimal nonTaxableAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount,
            String reason,
            Instant postedAt,
            String postedBy
    ) {
        this(tenantId, companyId, null, returnId, creditNoteNumber, invoiceId, invoiceNumber, returnDate,
                customerId, customerCode, customerName, taxableAmount, nonTaxableAmount, vatAmount,
                totalAmount, reason, postedAt, postedBy);
    }
}
