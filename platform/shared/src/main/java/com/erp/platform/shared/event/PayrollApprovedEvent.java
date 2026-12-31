package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PayrollApprovedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        Long payrollRunId,
        String runNumber,
        int bsYear,
        int bsMonth,
        LocalDate postingDate,
        BigDecimal totalGross,
        BigDecimal totalEmployerSsf,
        BigDecimal totalEmployeeSsf,
        BigDecimal totalEmployerEpf,
        BigDecimal totalEmployeeEpf,
        BigDecimal totalCit,
        BigDecimal totalTds,
        BigDecimal totalLoanDeduction,
        BigDecimal totalNetPay,
        Long salaryExpenseAccountId,
        Long employerSsfExpenseAccountId,
        Long salaryPayableAccountId,
        Long ssfPayableAccountId,
        Long epfPayableAccountId,
        Long citPayableAccountId,
        Long tdsPayableAccountId,
        Long advanceReceivableAccountId,
        String approvedBy
) {
}
