package com.erp.business.reports.tax.excise;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Schedule 4ग (अनुसूची ४ग) Monthly Excise Purchase Register.
 */
public record ExcisePurchaseRegisterResponse(
        int bsYear,
        int bsMonth,
        String nepaliMonthName,
        LocalDate periodStartDate,
        LocalDate periodEndDate,
        BigDecimal totalPurchaseValue,
        BigDecimal totalExciseAmount,
        BigDecimal totalClaimableCredit,
        BigDecimal totalCapitalizedExcise,
        List<Row> rows
) {
    public record Row(
            Long invoiceId,
            String invoiceNumber,
            LocalDate invoiceDateAd,
            String invoiceDateNp,
            String supplierName,
            String supplierPan,
            String itemCode,
            String itemName,
            BigDecimal purchaseValue,
            BigDecimal exciseAmount,
            boolean claimBack,
            BigDecimal claimableExciseCredit,
            BigDecimal capitalizedExcise
    ) {
    }
}
