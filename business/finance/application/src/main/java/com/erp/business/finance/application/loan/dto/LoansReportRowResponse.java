package com.erp.business.finance.application.loan.dto;

import com.erp.business.finance.domain.loan.LenderType;
import com.erp.business.finance.domain.loan.LoanStatus;
import com.erp.business.finance.domain.loan.LoanType;

import java.math.BigDecimal;

public record LoansReportRowResponse(
        Long loanId,
        String loanNumber,
        LenderType lenderType,
        String lenderName,
        LoanType loanType,
        LoanStatus status,
        BigDecimal annualInterestRate,
        BigDecimal openingBalance,
        BigDecimal receivedAmount,
        BigDecimal principalRepaid,
        BigDecimal interestAmount,
        BigDecimal tdsAmount,
        BigDecimal closingBalance,
        BigDecimal shortTermBalance,
        BigDecimal longTermBalance
) {
}
