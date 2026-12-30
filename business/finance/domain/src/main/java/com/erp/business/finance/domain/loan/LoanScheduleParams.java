package com.erp.business.finance.domain.loan;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Pure value object defining inputs to {@link LoanAmortizationEngine#generateSchedule(LoanScheduleParams)}.
 */
public record LoanScheduleParams(
        LoanType loanType,
        BigDecimal principal,
        BigDecimal annualInterestRate,
        int tenureMonths,
        int startInstalmentNo,
        LocalDate firstDueDate,
        BigDecimal overrideEmi,
        LocalDate asOfDate
) {
    public LoanScheduleParams {
        if (loanType == null) {
            loanType = LoanType.TERM_EMI;
        }
        if (startInstalmentNo <= 0) {
            startInstalmentNo = 1;
        }
        if (asOfDate == null) {
            asOfDate = LocalDate.now();
        }
    }

    public static LoanScheduleParams of(LoanType loanType,
                                        BigDecimal principal,
                                        BigDecimal annualInterestRate,
                                        int tenureMonths,
                                        LocalDate firstDueDate) {
        return new LoanScheduleParams(
                loanType,
                principal,
                annualInterestRate,
                tenureMonths,
                1,
                firstDueDate,
                null,
                LocalDate.now()
        );
    }
}
