package com.erp.business.finance.application.loan.dto;

import com.erp.business.finance.domain.loan.LoanType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record LoanStatementResponse(
        Long loanId,
        String loanNumber,
        String lenderName,
        LoanType loanType,
        String currencyCode,
        Long fiscalYearId,
        String fiscalYearCode,
        LocalDate fromDate,
        LocalDate toDate,
        BigDecimal openingBalance,
        List<LoanStatementLineResponse> lines,
        BigDecimal totalReceived,
        BigDecimal totalPrincipalRepaid,
        BigDecimal totalInterest,
        BigDecimal totalTds,
        BigDecimal closingBalance
) {
}
