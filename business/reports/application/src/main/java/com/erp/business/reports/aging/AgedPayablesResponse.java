package com.erp.business.reports.aging;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Aged Payables Working Capital Report (साहु भुक्तानी उमेर विश्लेषण).
 * Categorizes supplier outstanding bills into 0-30, 31-60, 61-90, and 90+ days aging buckets.
 */
public record AgedPayablesResponse(
        String companyName,
        String companyPan,
        LocalDate asOfDate,
        String asOfDateNp,
        BigDecimal totalCurrent,
        BigDecimal totalDays1To30,
        BigDecimal totalDays31To60,
        BigDecimal totalDays61To90,
        BigDecimal totalDaysOver90,
        BigDecimal grandTotalOutstanding,
        List<SupplierAgingRow> suppliers
) {
    public record SupplierAgingRow(
            Long supplierId,
            String supplierCode,
            String supplierName,
            String supplierTaxId,
            BigDecimal currentAmount,
            BigDecimal days1To30,
            BigDecimal days31To60,
            BigDecimal days61To90,
            BigDecimal daysOver90,
            BigDecimal totalOutstanding,
            List<AgedBillItem> bills
    ) {}

    public record AgedBillItem(
            Long invoiceId,
            String invoiceNumber,
            LocalDate invoiceDate,
            LocalDate dueDate,
            long daysOverdue,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal balanceAmount,
            String agingBucket
    ) {}
}

