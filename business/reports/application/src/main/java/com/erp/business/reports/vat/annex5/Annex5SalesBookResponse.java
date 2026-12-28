package com.erp.business.reports.vat.annex5;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Official Government of Nepal IRD Annex 5 Sales Book / Sales Register
 * (नेपाल सरकार, आन्तरिक राजस्व विभाग - अनुसूची ५: बिक्री खाता).
 * Compliant with Nepal VAT Rules 2052, Rule 23(1).
 */
public record Annex5SalesBookResponse(
        String companyName,
        String companyPan,
        String fiscalYearCode,
        int nepaliMonth,
        String nepaliMonthName,
        String fromDateNp,
        String toDateNp,
        List<SalesBookRow> entries,
        BigDecimal totalTaxableAmount,
        BigDecimal totalExemptAmount,
        BigDecimal totalZeroRatedAmount,
        BigDecimal totalVatAmount,
        BigDecimal grandTotalAmount,
        int totalRecords
) {
    public record SalesBookRow(
            Long id,
            String invoiceNumber,
            LocalDate invoiceDate,
            String invoiceDateNp,
            LocalDate transactionDate,
            String transactionDateNp,
            String customerName,
            String customerPan,
            BigDecimal taxableAmount,
            BigDecimal exemptAmount,
            BigDecimal zeroRatedAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount,
            String source, // "WHOLESALE" or "POS"
            String status,
            Long branchId
    ) {
        public SalesBookRow(
                Long id,
                String invoiceNumber,
                LocalDate invoiceDate,
                String invoiceDateNp,
                String customerName,
                String customerPan,
                BigDecimal taxableAmount,
                BigDecimal exemptAmount,
                BigDecimal zeroRatedAmount,
                BigDecimal vatAmount,
                BigDecimal totalAmount,
                String source,
                String status,
                Long branchId
        ) {
            this(
                    id, invoiceNumber, invoiceDate, invoiceDateNp,
                    invoiceDate, invoiceDateNp,
                    customerName, customerPan, taxableAmount, exemptAmount,
                    zeroRatedAmount, vatAmount, totalAmount, source, status, branchId
            );
        }
    }
}

