package com.erp.business.finance.application.loan.dto;

import com.erp.business.finance.domain.loan.DisbursementMode;
import com.erp.business.finance.domain.loan.LenderType;
import com.erp.business.finance.domain.loan.LoanStatus;
import com.erp.business.finance.domain.loan.LoanType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record LoanResponse(
        Long id,
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        String loanNumber,
        LenderType lenderType,
        String lenderName,
        String lenderPan,
        LoanType loanType,
        DisbursementMode disbursementMode,
        Long ledgerAccountId,
        Long linkedPurchaseBillId,
        BigDecimal principalAmount,
        BigDecimal outstandingPrincipal,
        BigDecimal sanctionedLimit,
        BigDecimal processingFee,
        BigDecimal baseRate,
        BigDecimal premiumRate,
        BigDecimal annualInterestRate,
        Integer tenureMonths,
        Integer instalmentsPaidOpening,
        Integer instalmentsPaidTotal,
        Integer remainingInstalments,
        LocalDate disbursementDate,
        LocalDate firstDueDate,
        LocalDate nextDueDate,
        BigDecimal emiAmount,
        boolean withholdTdsOnInterest,
        BigDecimal tdsRate,
        String currencyCode,
        LoanStatus status,
        boolean overdue,
        String notes,
        Instant createdAt,
        Instant updatedAt
) {
}
