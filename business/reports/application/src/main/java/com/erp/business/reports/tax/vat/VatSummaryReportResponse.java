package com.erp.business.reports.tax.vat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Monthly Bikram Sambat (BS) VAT Summary report payload matching Nepal IRD
 * Annex-10 aggregation across a fiscal year.
 */
public record VatSummaryReportResponse(
        Long companyId,
        String companyName,
        String panNumber,
        Long fiscalYearId,
        String fiscalYearCode,
        String periodRangeBs,
        Long branchId,
        List<VatMonthlySummaryRow> months,
        VatSummaryTotals totals
) {
    public record VatMonthlySummaryRow(
            String monthBs,
            int nepaliYear,
            int nepaliMonth,
            int monthOrder,
            LocalDate startDateAd,
            LocalDate endDateAd,
            BigDecimal totalSales,
            BigDecimal taxableSales,
            BigDecimal outputVat,
            BigDecimal totalPurchases,
            BigDecimal taxablePurchases,
            BigDecimal inputVat,
            BigDecimal netVatPayable
    ) {}

    public record VatSummaryTotals(
            BigDecimal totalSales,
            BigDecimal taxableSales,
            BigDecimal outputVat,
            BigDecimal totalPurchases,
            BigDecimal taxablePurchases,
            BigDecimal inputVat,
            BigDecimal netVatPayable
    ) {}
}
