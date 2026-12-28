package com.erp.business.reports.tax.excise;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Schedule 4ङ (अनुसूची ४ङ) Monthly Excise Return Worksheet summary.
 */
public record ExciseReturnWorksheetResponse(
        Long companyId,
        String companyName,
        String panNumber,
        boolean exciseEnabled,
        String exciseLicenseNo,
        int bsYear,
        int bsMonth,
        String nepaliMonthName,
        LocalDate periodStartDate,
        LocalDate periodEndDate,
        BigDecimal excisableSalesValue,
        BigDecimal outputExciseDebit,
        BigDecimal exportSalesValue,
        BigDecimal excisePurchaseValue,
        BigDecimal inputExciseCredit,
        BigDecimal capitalizedExciseAmount,
        BigDecimal creditBroughtForward,
        BigDecimal totalAvailableCredit,
        BigDecimal netExcisePayable,
        BigDecimal creditCarriedForward
) {
}
