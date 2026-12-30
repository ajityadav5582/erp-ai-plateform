package com.erp.business.finance.domain.loan;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure domain amortization & interest calculation engine.
 *
 * <p>Zero framework dependencies. Uses {@link BigDecimal} with {@link RoundingMode#HALF_UP}
 * and ensures zero rounding drift by absorbing any final-period residual into the last instalment.
 */
public final class LoanAmortizationEngine {

    private static final int MONEY_SCALE = 2;
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWELVE = new BigDecimal("12");
    private static final BigDecimal DAYS_IN_YEAR = new BigDecimal("365");
    private static final MathContext CALC_MC = MathContext.DECIMAL128;

    private LoanAmortizationEngine() {
    }

    public static BigDecimal calculateEmi(BigDecimal principal, BigDecimal annualRatePercent, int months) {
        if (principal == null || principal.signum() <= 0 || months <= 0) {
            return ZERO_MONEY;
        }
        if (annualRatePercent != null && annualRatePercent.signum() < 0) {
            throw new IllegalArgumentException("Annual interest rate cannot be negative");
        }
        if (annualRatePercent == null || annualRatePercent.compareTo(BigDecimal.ZERO) == 0) {
            return principal.divide(BigDecimal.valueOf(months), MONEY_SCALE, RoundingMode.HALF_UP);
        }

        BigDecimal monthlyRate = toMonthlyRate(annualRatePercent);
        BigDecimal onePlusR = BigDecimal.ONE.add(monthlyRate, CALC_MC);
        BigDecimal factor = onePlusR.pow(months, CALC_MC);
        BigDecimal numerator = principal.multiply(monthlyRate, CALC_MC).multiply(factor, CALC_MC);
        BigDecimal denominator = factor.subtract(BigDecimal.ONE, CALC_MC);

        return numerator.divide(denominator, MONEY_SCALE, RoundingMode.HALF_UP);
    }

    public static List<LoanScheduleLine> generateSchedule(LoanScheduleParams params) {
        if (params == null || params.principal() == null || params.principal().signum() <= 0) {
            return Collections.emptyList();
        }
        if (params.loanType() == LoanType.OVERDRAFT || params.tenureMonths() <= 0) {
            return Collections.emptyList();
        }
        if (params.annualInterestRate() != null && params.annualInterestRate().signum() < 0) {
            throw new IllegalArgumentException("Annual interest rate cannot be negative");
        }

        int months = params.tenureMonths();
        BigDecimal annualRate = params.annualInterestRate() != null ? params.annualInterestRate() : BigDecimal.ZERO;
        BigDecimal monthlyRate = toMonthlyRate(annualRate);
        LocalDate startDueDate = params.firstDueDate() != null ? params.firstDueDate() : LocalDate.now().plusMonths(1);
        LocalDate asOfDate = params.asOfDate();

        if (params.loanType() == LoanType.INTEREST_ONLY) {
            return generateInterestOnlySchedule(
                    params.principal(),
                    monthlyRate,
                    months,
                    params.startInstalmentNo(),
                    startDueDate,
                    asOfDate
            );
        }

        BigDecimal targetEmi = (params.overrideEmi() != null && params.overrideEmi().signum() > 0)
                ? params.overrideEmi().setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                : calculateEmi(params.principal(), annualRate, months);

        List<LoanScheduleLine> schedule = new ArrayList<>(months);
        BigDecimal remainingBalance = params.principal().setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        for (int i = 0; i < months; i++) {
            if (remainingBalance.signum() <= 0) {
                break;
            }
            int instalmentNo = params.startInstalmentNo() + i;
            LocalDate dueDate = startDueDate.plusMonths(i);
            BigDecimal opening = remainingBalance;
            BigDecimal interest = opening.multiply(monthlyRate, CALC_MC).setScale(MONEY_SCALE, RoundingMode.HALF_UP);

            BigDecimal principalPortion;
            BigDecimal emi;
            BigDecimal closing;

            if (i == months - 1) {
                principalPortion = opening;
                emi = principalPortion.add(interest).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                closing = ZERO_MONEY;
            } else {
                principalPortion = targetEmi.subtract(interest).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                if (principalPortion.signum() < 0) {
                    principalPortion = ZERO_MONEY;
                }
                if (principalPortion.compareTo(opening) >= 0) {
                    principalPortion = opening;
                    emi = principalPortion.add(interest).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    closing = ZERO_MONEY;
                } else {
                    emi = principalPortion.add(interest).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    closing = opening.subtract(principalPortion).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                }
            }

            boolean overdue = asOfDate != null && dueDate.isBefore(asOfDate);
            schedule.add(new LoanScheduleLine(
                    instalmentNo,
                    dueDate,
                    opening,
                    interest,
                    principalPortion,
                    emi,
                    closing,
                    overdue
            ));
            remainingBalance = closing;
        }

        return Collections.unmodifiableList(schedule);
    }

    public static BigDecimal calculateDayCountInterest(BigDecimal principal, BigDecimal annualRatePercent, long days) {
        if (principal == null || principal.signum() <= 0
                || annualRatePercent == null || annualRatePercent.signum() <= 0
                || days <= 0) {
            return ZERO_MONEY;
        }
        return principal
                .multiply(annualRatePercent, CALC_MC)
                .multiply(BigDecimal.valueOf(days), CALC_MC)
                .divide(HUNDRED.multiply(DAYS_IN_YEAR, CALC_MC), MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private static List<LoanScheduleLine> generateInterestOnlySchedule(
            BigDecimal principal,
            BigDecimal monthlyRate,
            int months,
            int startInstalmentNo,
            LocalDate firstDueDate,
            LocalDate asOfDate
    ) {
        List<LoanScheduleLine> schedule = new ArrayList<>(months);
        BigDecimal constantPrincipal = principal.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        for (int i = 0; i < months; i++) {
            int instalmentNo = startInstalmentNo + i;
            LocalDate dueDate = firstDueDate.plusMonths(i);
            BigDecimal interest = constantPrincipal.multiply(monthlyRate, CALC_MC).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            boolean isFinal = (i == months - 1);
            BigDecimal principalPortion = isFinal ? constantPrincipal : ZERO_MONEY;
            BigDecimal emi = interest.add(principalPortion).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            BigDecimal closing = isFinal ? ZERO_MONEY : constantPrincipal;
            boolean overdue = asOfDate != null && dueDate.isBefore(asOfDate);

            schedule.add(new LoanScheduleLine(
                    instalmentNo,
                    dueDate,
                    constantPrincipal,
                    interest,
                    principalPortion,
                    emi,
                    closing,
                    overdue
            ));
        }

        return Collections.unmodifiableList(schedule);
    }

    private static BigDecimal toMonthlyRate(BigDecimal annualRatePercent) {
        if (annualRatePercent == null || annualRatePercent.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        return annualRatePercent.divide(HUNDRED.multiply(TWELVE, CALC_MC), CALC_MC);
    }
}

