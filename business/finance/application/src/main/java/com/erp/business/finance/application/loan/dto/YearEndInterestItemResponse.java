package com.erp.business.finance.application.loan.dto;

import com.erp.business.finance.domain.loan.LoanType;

import java.math.BigDecimal;
import java.time.LocalDate;

public record YearEndInterestItemResponse(
        Long loanId,
        String loanNumber,
        String lenderName,
        LoanType loanType,
        BigDecimal outstandingPrincipal,
        BigDecimal annualInterestRate,
        LocalDate fromDate,
        LocalDate toDate,
        long daysAccrued,
        BigDecimal accruedInterest,
        boolean booked,
        Long accrualVoucherId,
        Long reversalVoucherId,
        LocalDate reversalDate
) {
}
