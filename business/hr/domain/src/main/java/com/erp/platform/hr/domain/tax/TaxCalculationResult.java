package com.erp.platform.hr.domain.tax;

import java.math.BigDecimal;

public record TaxCalculationResult(
        BigDecimal totalAllowableDeductions,
        BigDecimal annualTaxableIncome,
        BigDecimal annualSst,
        BigDecimal annualTds,
        BigDecimal femaleRebate,
        BigDecimal totalAnnualTax,
        BigDecimal monthlySst,
        BigDecimal monthlyTds
) {
}
