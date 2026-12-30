package com.erp.business.finance.domain.loan;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LoanAmortizationEngineTest {

    @Test
    @DisplayName("1. Standard reducing-balance EMI (1,000,000 @ 11.50% for 60 months) ends with closingBalance == 0.00")
    void standardReducingBalanceEmiEndsWithZeroClosingBalance() {
        BigDecimal principal = new BigDecimal("1000000.00");
        BigDecimal annualRate = new BigDecimal("11.5000");
        int months = 60;

        BigDecimal emi = LoanAmortizationEngine.calculateEmi(principal, annualRate, months);
        assertEquals(new BigDecimal("21992.61"), emi);

        List<LoanScheduleLine> schedule = LoanAmortizationEngine.generateSchedule(
                LoanScheduleParams.of(LoanType.TERM_EMI, principal, annualRate, months, LocalDate.of(2026, 2, 1))
        );

        assertEquals(60, schedule.size());
        LoanScheduleLine first = schedule.get(0);
        LoanScheduleLine last = schedule.get(schedule.size() - 1);

        assertEquals(1, first.instalmentNo());
        assertEquals(principal, first.openingBalance());
        assertEquals(60, last.instalmentNo());
        assertEquals(new BigDecimal("0.00"), last.closingBalance());

        BigDecimal sumPrincipal = schedule.stream()
                .map(LoanScheduleLine::principal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(principal, sumPrincipal);
    }

    @Test
    @DisplayName("2. 0% interest-free owner loan avoids division by zero and adjusts final row for rounding")
    void zeroPercentInterestFreeLoanDividesPrincipalEvenlyWithFinalAdjustment() {
        BigDecimal principal = new BigDecimal("100000.00");
        int months = 3;

        BigDecimal emi = assertDoesNotThrow(() ->
                LoanAmortizationEngine.calculateEmi(principal, BigDecimal.ZERO, months));
        assertEquals(new BigDecimal("33333.33"), emi);

        List<LoanScheduleLine> schedule = LoanAmortizationEngine.generateSchedule(
                LoanScheduleParams.of(LoanType.TERM_EMI, principal, BigDecimal.ZERO, months, LocalDate.of(2026, 2, 1))
        );

        assertEquals(3, schedule.size());
        assertEquals(new BigDecimal("0.00"), schedule.get(0).interest());
        assertEquals(new BigDecimal("33333.33"), schedule.get(0).principal());
        assertEquals(new BigDecimal("33333.33"), schedule.get(1).principal());
        assertEquals(new BigDecimal("33333.34"), schedule.get(2).principal());
        assertEquals(new BigDecimal("0.00"), schedule.get(2).closingBalance());

        BigDecimal sumPrincipal = schedule.stream()
                .map(LoanScheduleLine::principal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(principal, sumPrincipal);
    }

    @Test
    @DisplayName("3. INTEREST_ONLY loan keeps principal constant until final balloon instalment")
    void interestOnlyLoanKeepsPrincipalConstantUntilFinalBalloon() {
        BigDecimal principal = new BigDecimal("500000.00");
        BigDecimal annualRate = new BigDecimal("12.00");
        int months = 6;

        List<LoanScheduleLine> schedule = LoanAmortizationEngine.generateSchedule(
                LoanScheduleParams.of(LoanType.INTEREST_ONLY, principal, annualRate, months, LocalDate.of(2026, 2, 1))
        );

        assertEquals(6, schedule.size());
        for (int i = 0; i < months - 1; i++) {
            LoanScheduleLine line = schedule.get(i);
            assertEquals(principal, line.openingBalance());
            assertEquals(new BigDecimal("5000.00"), line.interest());
            assertEquals(new BigDecimal("0.00"), line.principal());
            assertEquals(new BigDecimal("5000.00"), line.emi());
            assertEquals(principal, line.closingBalance());
        }

        LoanScheduleLine balloon = schedule.get(months - 1);
        assertEquals(principal, balloon.openingBalance());
        assertEquals(new BigDecimal("5000.00"), balloon.interest());
        assertEquals(principal, balloon.principal());
        assertEquals(new BigDecimal("505000.00"), balloon.emi());
        assertEquals(new BigDecimal("0.00"), balloon.closingBalance());
    }

    @Test
    @DisplayName("Overdraft returns 0.00 EMI and empty schedule; day-count interest uses Actual/365")
    void overdraftAndDayCountInterestWork() {
        assertEquals(new BigDecimal("0.00"),
                LoanAmortizationEngine.calculateEmi(new BigDecimal("500000.00"), new BigDecimal("12.00"), 0));
        assertTrue(LoanAmortizationEngine.generateSchedule(
                LoanScheduleParams.of(LoanType.OVERDRAFT, new BigDecimal("500000.00"), new BigDecimal("12.00"), 12, LocalDate.now())
        ).isEmpty());

        BigDecimal dayInterest = LoanAmortizationEngine.calculateDayCountInterest(
                new BigDecimal("365000.00"), new BigDecimal("10.00"), 30);
        assertEquals(new BigDecimal("3000.00"), dayInterest);
    }
}

