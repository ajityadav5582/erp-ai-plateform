package com.erp.business.reports.vat.annex8;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Official Government of Nepal IRD Annex 8 Purchase Book / Purchase Register
 * (नेपाल सरकार, आन्तरिक राजस्व विभाग - अनुसूची ८: खरिद खाता).
 * Compliant with Nepal VAT Rules 2052, Rule 23(1).
 */
public record Annex8PurchaseBookResponse(
        String companyName,
        String companyPan,
        String fiscalYearCode,
        int nepaliMonth,
        String nepaliMonthName,
        String fromDateNp,
        String toDateNp,
        List<PurchaseBookRow> entries,
        BigDecimal totalTaxableAmount,
        BigDecimal totalExemptAmount,
        BigDecimal totalVatAmount,
        BigDecimal grandTotalAmount,
        int totalRecords
) {
    public record PurchaseBookRow(
            Long id,
            String invoiceNumber,
            LocalDate invoiceDate,
            String invoiceDateNp,
            String supplierName,
            String supplierPan,
            BigDecimal taxableAmount,
            BigDecimal exemptAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount,
            String status,
            Long branchId,
            String customsDeclarationNumber,
            boolean isImport
    ) {
        public PurchaseBookRow(
                Long id,
                String invoiceNumber,
                LocalDate invoiceDate,
                String invoiceDateNp,
                String supplierName,
                String supplierPan,
                BigDecimal taxableAmount,
                BigDecimal exemptAmount,
                BigDecimal vatAmount,
                BigDecimal totalAmount,
                String status,
                Long branchId
        ) {
            this(id, invoiceNumber, invoiceDate, invoiceDateNp, supplierName, supplierPan,
                    taxableAmount, exemptAmount, vatAmount, totalAmount, status, branchId, null, false);
        }
    }
}

