package com.erp.business.reports.tax.tds;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Nepal Income Tax Act 2058 (आयकर ऐन २०५८) TDS Withholding Register / e-TDS Return.
 * (कर कट्टी प्रतिवेदन - e-TDS अनुसूची विवरण)
 */
public record TdsRegisterResponse(
        String companyName,
        String companyPan,
        String fiscalYearCode,
        Integer nepaliMonth,
        String nepaliMonthName,
        LocalDate fromDate,
        LocalDate toDate,
        List<TdsRegisterRow> entries,
        BigDecimal totalTaxableBaseAmount,
        BigDecimal totalVatAmount,
        BigDecimal totalGrossAmount,
        BigDecimal totalTdsWithheld,
        BigDecimal totalNetPayable,
        List<TdsSectionSummary> sectionSummaries,
        int totalRecords
) {
    public record TdsRegisterRow(
            Long invoiceId,
            String invoiceNumber,
            LocalDate invoiceDate,
            String invoiceDateNp,
            Long supplierId,
            String supplierCode,
            String supplierName,
            String supplierPan,
            String tdsSection,
            BigDecimal tdsRate,
            BigDecimal taxableBaseAmount,
            BigDecimal vatAmount,
            BigDecimal grossAmount,
            BigDecimal tdsAmount,
            BigDecimal netPayableAmount,
            String status
    ) {}

    public record TdsSectionSummary(
            String section,
            String sectionName,
            BigDecimal rate,
            BigDecimal totalTaxableBase,
            BigDecimal totalTdsAmount,
            int transactionCount
    ) {}
}

