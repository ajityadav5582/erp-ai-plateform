package com.erp.business.sales.invoice.dto;

import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.domain.SalesInvoiceType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Read model for a sales (tax) invoice, carrying the IRD mandatory fields and the
 * VAT register breakdown.
 */
public record SalesInvoiceResponse(
        Long id,
        Long tenantId,
        Long companyId,
        String invoiceNumber,
        Long fiscalYearId,
        Long branchId,
        Long salesOrderId,
        String soNumber,
        Long deliveryId,
        String deliveryNumber,
        Long customerId,
        String customerCode,
        String customerName,
        String customerPanNumber,
        LocalDate invoiceDate,
        String invoiceDateNp,
        LocalDate dueDate,
        Boolean isTaxInvoice,
        SalesInvoiceType invoiceType,
        String currency,
        SalesInvoiceStatus status,
        BigDecimal subtotalAmount,
        BigDecimal taxableAmount,
        BigDecimal exemptAmount,
        BigDecimal zeroRatedAmount,
        BigDecimal vatAmount,
        BigDecimal totalAmount,
        BigDecimal paidAmount,
        BigDecimal balanceAmount,
        String notes,
        String paymentMethod,
        List<SalesInvoiceLineResponse> lines,
        Instant issuedAt,
        String issuedBy,
        Instant createdAt,
        Integer printCount,
        Instant firstPrintedAt,
        String printedBy,
        Instant lastPrintedAt,
        String lastPrintedBy,
        Integer version
) {
    public SalesInvoiceResponse(
            Long id,
            Long tenantId,
            Long companyId,
            String invoiceNumber,
            Long fiscalYearId,
            Long branchId,
            Long salesOrderId,
            String soNumber,
            Long deliveryId,
            String deliveryNumber,
            Long customerId,
            String customerCode,
            String customerName,
            String customerPanNumber,
            LocalDate invoiceDate,
            String invoiceDateNp,
            LocalDate dueDate,
            Boolean isTaxInvoice,
            SalesInvoiceType invoiceType,
            String currency,
            SalesInvoiceStatus status,
            BigDecimal subtotalAmount,
            BigDecimal taxableAmount,
            BigDecimal exemptAmount,
            BigDecimal zeroRatedAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal balanceAmount,
            String notes,
            List<SalesInvoiceLineResponse> lines,
            Integer printCount,
            Instant firstPrintedAt,
            String printedBy,
            Instant lastPrintedAt,
            String lastPrintedBy,
            Integer version
    ) {
        this(
                id, tenantId, companyId, invoiceNumber, fiscalYearId, branchId,
                salesOrderId, soNumber, deliveryId, deliveryNumber, customerId,
                customerCode, customerName, customerPanNumber, invoiceDate,
                invoiceDateNp, dueDate, isTaxInvoice, invoiceType, currency, status,
                subtotalAmount, taxableAmount, exemptAmount, zeroRatedAmount,
                vatAmount, totalAmount, paidAmount, balanceAmount, notes, null, lines,
                null, null, null, printCount, firstPrintedAt, printedBy,
                lastPrintedAt, lastPrintedBy, version
        );
    }
    public SalesInvoiceResponse(
            Long id,
            Long tenantId,
            Long companyId,
            String invoiceNumber,
            Long fiscalYearId,
            Long branchId,
            Long salesOrderId,
            String soNumber,
            Long deliveryId,
            String deliveryNumber,
            Long customerId,
            String customerCode,
            String customerName,
            String customerPanNumber,
            LocalDate invoiceDate,
            String invoiceDateNp,
            LocalDate dueDate,
            Boolean isTaxInvoice,
            String currency,
            SalesInvoiceStatus status,
            BigDecimal subtotalAmount,
            BigDecimal taxableAmount,
            BigDecimal exemptAmount,
            BigDecimal zeroRatedAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal balanceAmount,
            String notes,
            List<SalesInvoiceLineResponse> lines,
            Integer printCount,
            Instant lastPrintedAt,
            String lastPrintedBy,
            Integer version
    ) {
        this(
                id, tenantId, companyId, invoiceNumber, fiscalYearId, branchId,
                salesOrderId, soNumber, deliveryId, deliveryNumber, customerId,
                customerCode, customerName, customerPanNumber, invoiceDate,
                invoiceDateNp, dueDate, isTaxInvoice, SalesInvoiceType.TAX_INVOICE,
                currency, status, subtotalAmount, taxableAmount, exemptAmount,
                zeroRatedAmount, vatAmount, totalAmount, paidAmount, balanceAmount,
                notes, null, lines, null, null, null, printCount, null, null, lastPrintedAt, lastPrintedBy, version
        );
    }

    public SalesInvoiceResponse(
            Long id,
            Long tenantId,
            Long companyId,
            String invoiceNumber,
            Long fiscalYearId,
            Long branchId,
            Long salesOrderId,
            String soNumber,
            Long deliveryId,
            String deliveryNumber,
            Long customerId,
            String customerCode,
            String customerName,
            String customerPanNumber,
            LocalDate invoiceDate,
            String invoiceDateNp,
            LocalDate dueDate,
            Boolean isTaxInvoice,
            String currency,
            SalesInvoiceStatus status,
            BigDecimal subtotalAmount,
            BigDecimal taxableAmount,
            BigDecimal exemptAmount,
            BigDecimal zeroRatedAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal balanceAmount,
            String notes,
            List<SalesInvoiceLineResponse> lines,
            Integer version
    ) {
        this(
                id, tenantId, companyId, invoiceNumber, fiscalYearId, branchId,
                salesOrderId, soNumber, deliveryId, deliveryNumber, customerId,
                customerCode, customerName, customerPanNumber, invoiceDate,
                invoiceDateNp, dueDate, isTaxInvoice, SalesInvoiceType.TAX_INVOICE,
                currency, status, subtotalAmount, taxableAmount, exemptAmount,
                zeroRatedAmount, vatAmount, totalAmount, paidAmount, balanceAmount,
                notes, null, lines, null, null, null, 0, null, null, null, null, version
        );
    }
}
