package com.erp.business.hr.domain.payroll;

import java.math.BigDecimal;
import java.util.List;

public record PayrollCalculationResult(
        BigDecimal basicSalary,
        BigDecimal overtimePay,
        BigDecimal unpaidLeaveDeduction,
        BigDecimal grossPay,
        BigDecimal taxableMonthlyGross,
        BigDecimal ssfBaseAmount,
        BigDecimal ssfEmployee,
        BigDecimal ssfEmployer,
        BigDecimal epfEmployee,
        BigDecimal epfEmployer,
        BigDecimal citDeduction,
        BigDecimal loanDeduction,
        BigDecimal monthlySst,
        BigDecimal monthlyTds,
        BigDecimal totalDeductions,
        BigDecimal netPay,
        List<PayrollComputedLine> lines
) {
}
