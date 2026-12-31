package com.erp.business.hr.domain.payroll;

import com.erp.business.hr.domain.exception.HrValidationException;
import com.erp.platform.hr.domain.tax.PayrollRoundingMode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PayrollLineCalculatorTest {

    private final PayrollLineCalculator calculator = new PayrollLineCalculator();

    @Test
    void computesOvertimeUnpaidLeaveSsfAndPendingLoanEmi() {
        PayrollCalculationInput input = new PayrollCalculationInput(
                new BigDecimal("26000"),
                26,
                new BigDecimal("2"),
                new BigDecimal("4"),
                new BigDecimal("1.50"),
                List.of(new PayrollComponentRule(
                        "DA",
                        "Dearness Allowance",
                        ComponentType.EARNING,
                        CalculationType.PERCENT_OF_BASIC,
                        new BigDecimal("10"),
                        true,
                        false
                )),
                true,
                new BigDecimal("11.00"),
                new BigDecimal("20.00"),
                false,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("3000"),
                BigDecimal.ZERO,
                new BigDecimal("500"),
                PayrollRoundingMode.TWO_DECIMALS
        );

        PayrollCalculationResult result = calculator.calculate(input);

        assertEquals(0, result.overtimePay().compareTo(new BigDecimal("750")));
        assertEquals(0, result.unpaidLeaveDeduction().compareTo(new BigDecimal("2000")));
        assertEquals(0, result.grossPay().compareTo(new BigDecimal("27350")));
        assertEquals(0, result.ssfEmployee().compareTo(new BigDecimal("2860")));
        assertEquals(0, result.ssfEmployer().compareTo(new BigDecimal("5200")));
        assertEquals(0, result.loanDeduction().compareTo(new BigDecimal("3000")));
        assertEquals(0, result.totalDeductions().compareTo(new BigDecimal("6360")));
        assertEquals(0, result.netPay().compareTo(new BigDecimal("20990")));
        assertTrue(result.lines().stream().anyMatch(line -> "LOAN_EMI".equals(line.componentCode())));
        assertTrue(result.lines().stream().anyMatch(line -> "OVERTIME".equals(line.componentCode())));
    }

    @Test
    void negativeNetPay_throwsHrValidationException() {
        PayrollCalculationInput input = new PayrollCalculationInput(
                new BigDecimal("10000"),
                26,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("1.50"),
                List.of(),
                true,
                new BigDecimal("11.00"),
                new BigDecimal("20.00"),
                false,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("12000"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                PayrollRoundingMode.TWO_DECIMALS
        );

        assertThrows(HrValidationException.class, () -> calculator.calculate(input));
    }
}
