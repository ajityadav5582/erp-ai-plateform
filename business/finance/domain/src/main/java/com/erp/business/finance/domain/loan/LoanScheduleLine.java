package com.erp.business.finance.domain.loan;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Pure value object representing a single instalment row in a loan repayment schedule.
 */
public record LoanScheduleLine(
        int instalmentNo,
        LocalDate dueDate,
        BigDecimal openingBalance,
        BigDecimal interest,
        BigDecimal principal,
        BigDecimal emi,
        BigDecimal closingBalance,
        boolean overdue
) {
}
