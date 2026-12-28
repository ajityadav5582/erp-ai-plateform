package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Emitted when a B2B or direct Sales Invoice is issued.
 * Used by the finance/accounting module to recognize revenue and debit Accounts Receivable.
 */
public record SalesInvoiceIssuedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        Long invoiceId,
        String invoiceNumber,
        Long customerId,
        String customerName,
        String customerPan,
        LocalDate invoiceDate,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal taxableAmount,
        BigDecimal nonTaxableAmount,
        BigDecimal vatAmount,
        BigDecimal totalAmount,
        String invoiceType,
        Instant issuedAt,
        String issuedBy,
        List<SalesInvoiceItemLine> lines,
        BigDecimal exciseAmount
) {
    public SalesInvoiceIssuedEvent(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            Long invoiceId,
            String invoiceNumber,
            Long customerId,
            String customerName,
            String customerPan,
            LocalDate invoiceDate,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxableAmount,
            BigDecimal nonTaxableAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount,
            String invoiceType,
            Instant issuedAt,
            String issuedBy,
            List<SalesInvoiceItemLine> lines
    ) {
        this(tenantId, companyId, branchId, fiscalYearId, invoiceId, invoiceNumber, customerId, customerName, customerPan,
                invoiceDate, subtotal, discountAmount, taxableAmount, nonTaxableAmount, vatAmount,
                totalAmount, invoiceType, issuedAt, issuedBy, lines, BigDecimal.ZERO);
    }

    public SalesInvoiceIssuedEvent(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long invoiceId,
            String invoiceNumber,
            Long customerId,
            String customerName,
            String customerPan,
            LocalDate invoiceDate,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxableAmount,
            BigDecimal nonTaxableAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount,
            String invoiceType,
            Instant issuedAt,
            String issuedBy,
            List<SalesInvoiceItemLine> lines
    ) {
        this(tenantId, companyId, branchId, null, invoiceId, invoiceNumber, customerId, customerName, customerPan,
                invoiceDate, subtotal, discountAmount, taxableAmount, nonTaxableAmount, vatAmount,
                totalAmount, invoiceType, issuedAt, issuedBy, lines, BigDecimal.ZERO);
    }

    /**
     * Backwards-compatible constructor for callers without branchId.
     */
    public SalesInvoiceIssuedEvent(
            Long tenantId,
            Long companyId,
            Long invoiceId,
            String invoiceNumber,
            Long customerId,
            String customerName,
            String customerPan,
            LocalDate invoiceDate,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxableAmount,
            BigDecimal nonTaxableAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount,
            String invoiceType,
            Instant issuedAt,
            String issuedBy,
            List<SalesInvoiceItemLine> lines
    ) {
        this(tenantId, companyId, null, null, invoiceId, invoiceNumber, customerId, customerName, customerPan,
                invoiceDate, subtotal, discountAmount, taxableAmount, nonTaxableAmount, vatAmount,
                totalAmount, invoiceType, issuedAt, issuedBy, lines, BigDecimal.ZERO);
    }

    public record SalesInvoiceItemLine(
            Long itemId,
            String itemCode,
            String itemName,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal taxRate,
            BigDecimal taxAmount,
            BigDecimal lineTotal
    ) {}
}
