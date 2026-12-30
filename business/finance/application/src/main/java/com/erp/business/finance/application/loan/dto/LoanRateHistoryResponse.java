package com.erp.business.finance.application.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LoanRateHistoryResponse(
        Long id,
        LocalDate effectiveDate,
        BigDecimal baseRate,
        BigDecimal premiumRate,
        BigDecimal annualInterestRate,
        BigDecimal recalculatedEmi,
        String reason
) {
}
