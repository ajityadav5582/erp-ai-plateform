package com.erp.business.finance.application.loan.dto;

import com.erp.business.finance.domain.loan.DisbursementMode;
import com.erp.business.finance.domain.loan.LenderType;
import com.erp.business.finance.domain.loan.LoanType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateLoanRequest(
        Long branchId,
        Long fiscalYearId,
        @Size(max = 40) String loanNumber,
        @NotNull(message = "Lender type is required") LenderType lenderType,
        @NotBlank(message = "Lender name is required") @Size(max = 200) String lenderName,
        @Size(max = 30) String lenderPan,
        @NotNull(message = "Loan type is required") LoanType loanType,
        @NotNull(message = "Disbursement mode is required") DisbursementMode disbursementMode,
        Long ledgerAccountId,
        Long bankAccountId,
        Long linkedPurchaseBillId,
        @NotNull(message = "Principal amount is required") @DecimalMin(value = "0.01", message = "Principal amount must be positive") BigDecimal principalAmount,
        @DecimalMin(value = "0.00", message = "Outstanding principal cannot be negative") BigDecimal outstandingPrincipal,
        @DecimalMin(value = "0.00", message = "Sanctioned limit cannot be negative") BigDecimal sanctionedLimit,
        @DecimalMin(value = "0.00", message = "Processing fee cannot be negative") BigDecimal processingFee,
        @DecimalMin(value = "0.00", message = "Base rate cannot be negative") BigDecimal baseRate,
        @DecimalMin(value = "0.00", message = "Premium rate cannot be negative") BigDecimal premiumRate,
        @DecimalMin(value = "0.00", message = "Annual interest rate cannot be negative") BigDecimal annualInterestRate,
        @Min(value = 0, message = "Tenure months cannot be negative") Integer tenureMonths,
        @Min(value = 0, message = "Opening paid instalments cannot be negative") Integer instalmentsPaidOpening,
        @NotNull(message = "Disbursement date is required") LocalDate disbursementDate,
        LocalDate firstDueDate,
        @DecimalMin(value = "0.00", message = "EMI amount cannot be negative") BigDecimal emiAmount,
        Boolean withholdTdsOnInterest,
        @DecimalMin(value = "0.00", message = "TDS rate cannot be negative") BigDecimal tdsRate,
        @Size(max = 10) String currencyCode,
        @Size(max = 1000) String notes
) {
}
