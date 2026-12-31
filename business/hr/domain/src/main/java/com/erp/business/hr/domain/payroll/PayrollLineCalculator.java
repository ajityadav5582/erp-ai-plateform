package com.erp.business.hr.domain.payroll;

import com.erp.business.hr.domain.exception.HrValidationException;
import com.erp.platform.hr.domain.tax.PayrollRoundingMode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure, stateless monthly payroll line calculator handling configurable earning/deduction rules,
 * attendance adjustments (overtime & unpaid leave), SSF/EPF/CIT, statutory tax deductions,
 * and pending employee loan EMI recovery. Zero Spring or JPA dependencies.
 */
public final class PayrollLineCalculator {

    private static final int SCALE = 4;
    private static final BigDecimal ZERO = scale(BigDecimal.ZERO);
    private static final BigDecimal HUNDRED = new BigDecimal("100.0000");
    private static final BigDecimal HOURS_PER_DAY = new BigDecimal("8.0000");

    public PayrollCalculationResult calculate(PayrollCalculationInput input) {
        if (input == null) {
            throw new HrValidationException("Payroll calculation input must not be null");
        }
        if (input.standardWorkingDays() < 1) {
            throw new HrValidationException("standardWorkingDays must be at least 1");
        }
        if (input.baseMonthlySalary() != null && input.baseMonthlySalary().signum() < 0) {
            throw new HrValidationException("baseMonthlySalary must not be negative");
        }
        if (input.unpaidLeaveDays() != null && input.unpaidLeaveDays().signum() < 0) {
            throw new HrValidationException("unpaidLeaveDays must not be negative");
        }
        if (input.overtimeHours() != null && input.overtimeHours().signum() < 0) {
            throw new HrValidationException("overtimeHours must not be negative");
        }

        PayrollRoundingMode roundingMode = input.roundingMode() != null
                ? input.roundingMode()
                : PayrollRoundingMode.TWO_DECIMALS;

        BigDecimal baseSalary = nonNeg(input.baseMonthlySalary());
        BigDecimal workingDays = BigDecimal.valueOf(input.standardWorkingDays());
        BigDecimal dailyRate = baseSalary.divide(workingDays, SCALE, RoundingMode.HALF_UP);
        BigDecimal hourlyRate = dailyRate.divide(HOURS_PER_DAY, SCALE, RoundingMode.HALF_UP);
        BigDecimal otMultiplier = input.overtimeMultiplier() != null && input.overtimeMultiplier().signum() > 0
                ? scale(input.overtimeMultiplier())
                : new BigDecimal("1.5000");

        BigDecimal overtimePay = roundingMode.round(
                hourlyRate.multiply(otMultiplier).multiply(nonNeg(input.overtimeHours()))
        );
        BigDecimal unpaidLeaveDeduction = roundingMode.round(
                dailyRate.multiply(nonNeg(input.unpaidLeaveDays()))
        );

        List<PayrollComponentRule> rules = input.components() != null ? input.components() : List.of();
        List<PayrollComputedLine> lines = new ArrayList<>();
        lines.add(new PayrollComputedLine("BASIC", "Basic Salary", ComponentType.EARNING, roundingMode.round(baseSalary)));

        BigDecimal pass1Earnings = ZERO;
        BigDecimal pass1Taxable = ZERO;
        BigDecimal ssfBase = baseSalary;
        List<PayrollComputedLine> earningComponentLines = new ArrayList<>();

        for (PayrollComponentRule rule : rules) {
            if (rule.componentType() != ComponentType.EARNING
                    || rule.calculationType() == CalculationType.PERCENT_OF_GROSS) {
                continue;
            }
            BigDecimal amount = evaluateRuleAmount(rule, baseSalary, ZERO, roundingMode);
            earningComponentLines.add(new PayrollComputedLine(rule.code(), rule.name(), ComponentType.EARNING, amount));
            pass1Earnings = pass1Earnings.add(amount);
            if (rule.isTaxable()) {
                pass1Taxable = pass1Taxable.add(amount);
            }
            if (rule.isSsfBase()) {
                ssfBase = ssfBase.add(amount);
            }
        }

        BigDecimal grossBeforeGrossPct = scale(baseSalary.add(pass1Earnings).add(overtimePay));
        BigDecimal pass2Earnings = ZERO;
        BigDecimal pass2Taxable = ZERO;

        for (PayrollComponentRule rule : rules) {
            if (rule.componentType() != ComponentType.EARNING
                    || rule.calculationType() != CalculationType.PERCENT_OF_GROSS) {
                continue;
            }
            BigDecimal amount = evaluateRuleAmount(rule, baseSalary, grossBeforeGrossPct, roundingMode);
            earningComponentLines.add(new PayrollComputedLine(rule.code(), rule.name(), ComponentType.EARNING, amount));
            pass2Earnings = pass2Earnings.add(amount);
            if (rule.isTaxable()) {
                pass2Taxable = pass2Taxable.add(amount);
            }
            if (rule.isSsfBase()) {
                ssfBase = ssfBase.add(amount);
            }
        }

        lines.addAll(earningComponentLines);
        if (overtimePay.signum() > 0) {
            lines.add(new PayrollComputedLine("OVERTIME", "Overtime Pay", ComponentType.EARNING, overtimePay));
        }

        BigDecimal totalEarnings = scale(baseSalary.add(pass1Earnings).add(pass2Earnings).add(overtimePay));
        BigDecimal grossPay = roundingMode.round(totalEarnings.subtract(unpaidLeaveDeduction).max(ZERO));
        BigDecimal taxableMonthlyGross = roundingMode.round(
                baseSalary.add(pass1Taxable).add(pass2Taxable).add(overtimePay)
                        .subtract(unpaidLeaveDeduction)
                        .max(ZERO)
        );

        if (unpaidLeaveDeduction.signum() > 0) {
            lines.add(new PayrollComputedLine(
                    "UNPAID_LEAVE", "Unpaid Leave Deduction", ComponentType.DEDUCTION, unpaidLeaveDeduction
            ));
        }

        BigDecimal customDeductions = ZERO;
        for (PayrollComponentRule rule : rules) {
            if (rule.componentType() != ComponentType.DEDUCTION) {
                continue;
            }
            BigDecimal amount = evaluateRuleAmount(rule, baseSalary, grossPay, roundingMode);
            if (amount.signum() > 0) {
                lines.add(new PayrollComputedLine(rule.code(), rule.name(), ComponentType.DEDUCTION, amount));
                customDeductions = customDeductions.add(amount);
            }
        }

        ssfBase = roundingMode.round(ssfBase);

        BigDecimal ssfEmployee = input.enableSsf()
                ? roundingMode.round(percentOf(ssfBase, input.ssfEmployeeRate()))
                : ZERO;
        BigDecimal ssfEmployer = input.enableSsf()
                ? roundingMode.round(percentOf(ssfBase, input.ssfEmployerRate()))
                : ZERO;
        BigDecimal epfEmployee = input.enableEpf()
                ? roundingMode.round(percentOf(ssfBase, input.epfEmployeeRate()))
                : ZERO;
        BigDecimal epfEmployer = input.enableEpf()
                ? roundingMode.round(percentOf(ssfBase, input.epfEmployerRate()))
                : ZERO;
        BigDecimal citDeduction = roundingMode.round(nonNeg(input.citDeduction()));
        BigDecimal monthlySst = roundingMode.round(nonNeg(input.monthlySst()));
        BigDecimal monthlyTds = roundingMode.round(nonNeg(input.monthlyTds()));
        BigDecimal loanDeduction = roundingMode.round(nonNeg(input.pendingLoanEmi()));

        addDeductionIfPositive(lines, "SSF_EMP", "SSF Employee Contribution", ssfEmployee);
        addDeductionIfPositive(lines, "EPF_EMP", "EPF Employee Contribution", epfEmployee);
        addDeductionIfPositive(lines, "CIT", "CIT Deduction", citDeduction);
        addDeductionIfPositive(lines, "SST", "Social Security Tax (SST)", monthlySst);
        addDeductionIfPositive(lines, "TDS", "Income Tax (TDS)", monthlyTds);
        addDeductionIfPositive(lines, "LOAN_EMI", "Staff Loan / Advance EMI", loanDeduction);

        BigDecimal totalDeductions = scale(
                customDeductions
                        .add(ssfEmployee)
                        .add(epfEmployee)
                        .add(citDeduction)
                        .add(monthlySst)
                        .add(monthlyTds)
                        .add(loanDeduction)
        );
        BigDecimal netPay = roundingMode.round(grossPay.subtract(totalDeductions));
        if (netPay.signum() < 0) {
            throw new HrValidationException("Net pay cannot be negative: " + netPay.toPlainString());
        }

        return new PayrollCalculationResult(
                roundingMode.round(baseSalary),
                overtimePay,
                unpaidLeaveDeduction,
                grossPay,
                taxableMonthlyGross,
                ssfBase,
                ssfEmployee,
                ssfEmployer,
                epfEmployee,
                epfEmployer,
                citDeduction,
                loanDeduction,
                monthlySst,
                monthlyTds,
                totalDeductions,
                netPay,
                Collections.unmodifiableList(lines)
        );
    }

    private static void addDeductionIfPositive(
            List<PayrollComputedLine> lines,
            String code,
            String name,
            BigDecimal amount
    ) {
        if (amount != null && amount.signum() > 0) {
            lines.add(new PayrollComputedLine(code, name, ComponentType.DEDUCTION, amount));
        }
    }

    private static BigDecimal evaluateRuleAmount(
            PayrollComponentRule rule,
            BigDecimal baseSalary,
            BigDecimal grossBase,
            PayrollRoundingMode roundingMode
    ) {
        BigDecimal value = nonNeg(rule.value());
        return switch (rule.calculationType()) {
            case FIXED -> roundingMode.round(value);
            case PERCENT_OF_BASIC -> roundingMode.round(percentOf(baseSalary, value));
            case PERCENT_OF_GROSS -> roundingMode.round(percentOf(grossBase, value));
        };
    }

    private static BigDecimal percentOf(BigDecimal base, BigDecimal pct) {
        return base.multiply(nonNeg(pct)).divide(HUNDRED, SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nonNeg(BigDecimal value) {
        return value == null || value.signum() < 0 ? ZERO : scale(value);
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(SCALE, RoundingMode.HALF_UP);
    }
}
