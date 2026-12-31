package com.erp.business.hr.application.model;

import com.erp.business.hr.domain.payroll.ComponentType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class PayrollRunModels {

    private PayrollRunModels() {
    }

    public record PayrollRunItemLineDto(
            Long id,
            String componentCode,
            String componentName,
            ComponentType componentType,
            BigDecimal amount
    ) {
    }

    public record PayrollRunItemDto(
            Long id,
            Long branchId,
            Long payrollRunId,
            Long employeeId,
            String employeeCode,
            String employeeName,
            BigDecimal grossPay,
            BigDecimal ssfEmployee,
            BigDecimal ssfEmployer,
            BigDecimal epfEmployee,
            BigDecimal epfEmployer,
            BigDecimal citDeduction,
            BigDecimal taxableAnnualIncome,
            BigDecimal monthlyTds,
            BigDecimal monthlySst,
            BigDecimal loanDeduction,
            BigDecimal unpaidLeaveDeduction,
            BigDecimal overtimePay,
            BigDecimal netPay,
            HrEnums.PayrollItemPaymentStatus paymentStatus,
            String paymentMethod,
            Instant paidAt,
            List<PayrollRunItemLineDto> lines
    ) {
    }

    public record PayrollRunDto(
            Long id,
            Long branchId,
            Long fiscalYearId,
            int bsYear,
            int bsMonth,
            String runNumber,
            HrEnums.PayrollRunStatus status,
            BigDecimal totalGross,
            BigDecimal totalDeductions,
            BigDecimal totalEmployerSsf,
            BigDecimal totalTds,
            BigDecimal totalNet,
            String accrualJvRef,
            String disbursementJvRef,
            String approvedBy,
            Instant approvedAt,
            String approvedDateNp,
            String disbursedBy,
            Instant disbursedAt,
            String disbursedDateNp
    ) {
    }

    public record CreatePayrollRunRequest(
            Long branchId,
            Long fiscalYearId,
            @Min(2000) @Max(2199) int bsYear,
            @Min(1) @Max(12) int bsMonth
    ) {
    }

    public record CalculatePayrollRunRequest(
            String fiscalYearLabel
    ) {
    }

    public record ApprovePayrollRunRequest(
            LocalDate postingDate
    ) {
    }

    public record DisbursePayrollRunRequest(
            Long paymentAccountId,
            String paymentReference,
            String paymentMethod,
            LocalDate disbursementDate,
            List<Long> holdEmployeeIds
    ) {
    }
}
