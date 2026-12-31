package com.erp.business.hr.application.model;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class PayrollLoanModels {

    private PayrollLoanModels() {
    }

    public record PayrollLoanInstallmentDto(
            Long id,
            Long loanId,
            int installmentNo,
            int dueBsYear,
            int dueBsMonth,
            BigDecimal principalPart,
            BigDecimal interestPart,
            BigDecimal totalEmi,
            HrEnums.LoanInstallmentStatus status,
            Long payrollRunItemId,
            String skipReason
    ) {
    }

    public record PayrollLoanDto(
            Long id,
            Long branchId,
            Long employeeId,
            String employeeCode,
            String employeeName,
            HrEnums.PayrollLoanType loanType,
            BigDecimal principalAmount,
            BigDecimal interestRate,
            int installmentCount,
            BigDecimal monthlyEmi,
            BigDecimal outstandingBalance,
            LocalDate disbursedDate,
            String disbursedDateNp,
            HrEnums.PayrollLoanStatus status,
            String sourceReference,
            List<PayrollLoanInstallmentDto> installments
    ) {
    }

    public record RequestLoanCommand(
            Long branchId,
            @NotNull Long employeeId,
            @NotNull HrEnums.PayrollLoanType loanType,
            @NotNull @DecimalMin("1") BigDecimal principalAmount,
            @NotNull @DecimalMin("0") BigDecimal interestRate,
            @Min(1) int installmentCount
    ) {
    }

    public record DisburseLoanRequest(
            LocalDate disbursementDate,
            Long paymentAccountId,
            @Min(2000) @Max(2199) int startBsYear,
            @Min(1) @Max(12) int startBsMonth
    ) {
    }

    public record SkipInstallmentRequest(
            @NotBlank String reason
    ) {
    }
}
