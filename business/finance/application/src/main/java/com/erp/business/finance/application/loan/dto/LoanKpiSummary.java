package com.erp.business.finance.application.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LoanKpiSummary(
        BigDecimal totalOwed,
        BigDecimal monthlyInstalments,
        int overdueCount,
        NextInstalmentInfo nextInstalment
) {
    public record NextInstalmentInfo(
            Long loanId,
            String loanNumber,
            String lenderName,
            LocalDate dueDate,
            BigDecimal amount
    ) {
    }
}
