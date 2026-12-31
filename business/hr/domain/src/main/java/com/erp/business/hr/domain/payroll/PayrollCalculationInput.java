package com.erp.business.hr.domain.payroll;

import com.erp.platform.hr.domain.tax.PayrollRoundingMode;

import java.math.BigDecimal;
import java.util.List;

public record PayrollCalculationInput(
        BigDecimal baseMonthlySalary,
        int standardWorkingDays,
        BigDecimal unpaidLeaveDays,
        BigDecimal overtimeHours,
        BigDecimal overtimeMultiplier,
        List<PayrollComponentRule> components,
        boolean enableSsf,
        BigDecimal ssfEmployeeRate,
        BigDecimal ssfEmployerRate,
        boolean enableEpf,
        BigDecimal epfEmployeeRate,
        BigDecimal epfEmployerRate,
        BigDecimal citDeduction,
        BigDecimal pendingLoanEmi,
        BigDecimal monthlySst,
        BigDecimal monthlyTds,
        PayrollRoundingMode roundingMode
) {
}
