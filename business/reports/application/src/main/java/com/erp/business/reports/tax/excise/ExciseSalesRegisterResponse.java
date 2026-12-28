package com.erp.business.reports.tax.excise;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Schedule 4घ (अनुसूची ४घ) Monthly Excise Sales Register.
 */
public record ExciseSalesRegisterResponse(
        int bsYear,
        int bsMonth,
        String nepaliMonthName,
        LocalDate periodStartDate,
        LocalDate periodEndDate,
        BigDecimal totalExcisableValue,
        BigDecimal totalExportValue,
        BigDecimal totalExciseDebit,
        BigDecimal totalVatAmount,
        BigDecimal grandTotal,
        List<Row> rows
) {
    public record Row(
            Long invoiceId,
            String invoiceNumber,
            LocalDate invoiceDateAd,
            String invoiceDateNp,
            String buyerName,
            String buyerPan,
            boolean exportSale,
            BigDecimal excisableValue,
            BigDecimal exportValue,
            BigDecimal exciseAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount
    ) {
    }
}
