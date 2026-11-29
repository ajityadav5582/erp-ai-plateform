package com.erp.business.reports.aging;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Aged Receivables Working Capital Report (उधारो असुली उमेर विश्लेषण).
 * Categorizes customer outstanding invoice balances into 0-30, 31-60, 61-90, and 90+ days aging buckets.
 */
public record AgedReceivablesResponse(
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
        List<CustomerAgingRow> customers
) {
    public record CustomerAgingRow(
            Long customerId,
            String customerCode,
            String customerName,
            String customerPan,
            String phone,
            BigDecimal currentAmount,
            BigDecimal days1To30,
            BigDecimal days31To60,
            BigDecimal days61To90,
            BigDecimal daysOver90,
            BigDecimal totalOutstanding,
            List<AgedInvoiceItem> invoices
    ) {}

    public record AgedInvoiceItem(
            Long invoiceId,
            String invoiceNumber,
            LocalDate invoiceDate,
            String invoiceDateNp,
            LocalDate dueDate,
            long daysOverdue,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal balanceAmount,
            String agingBucket
    ) {}
}

