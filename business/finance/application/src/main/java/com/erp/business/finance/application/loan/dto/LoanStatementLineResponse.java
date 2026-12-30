package com.erp.business.finance.application.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LoanStatementLineResponse(
        LocalDate date,
        String reference,
        String entryType,
        String description,
        BigDecimal receivedAmount,
        BigDecimal principalRepaid,
        BigDecimal interestAmount,
        BigDecimal penalCharges,
        BigDecimal tdsAmount,
        BigDecimal netPaid,
        BigDecimal runningBalance
) {
}
