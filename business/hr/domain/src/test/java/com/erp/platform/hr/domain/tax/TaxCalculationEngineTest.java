package com.erp.platform.hr.domain.tax;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TaxCalculationEngineTest {

    private static final List<TaxSlabRule> FY_2083_84_SLABS = List.of(
            new TaxSlabRule(BigDecimal.ZERO, new BigDecimal("1000000"), new BigDecimal("1.00"), true, 1),
            new TaxSlabRule(new BigDecimal("1000000"), new BigDecimal("1500000"), new BigDecimal("10.00"), false, 2),
            new TaxSlabRule(new BigDecimal("1500000"), new BigDecimal("2500000"), new BigDecimal("20.00"), false, 3),
            new TaxSlabRule(new BigDecimal("2500000"), new BigDecimal("4000000"), new BigDecimal("27.00"), false, 4),
            new TaxSlabRule(new BigDecimal("4000000"), null, new BigDecimal("29.00"), false, 5)
    );

    private final TaxCalculationEngine engine = new TaxCalculationEngine();

    @Test
    void progressiveSlabs_acrossAllFiveBands_computesExactTax() {
        TaxCalculationResult result = engine.calculate(new TaxCalculationInput(
                new BigDecimal("5000000"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                RemoteAreaCategory.NONE,
                false,
                false,
                false,
                true,
                BigDecimal.ZERO,
                12,
                FY_2083_84_SLABS,
                PayrollRoundingMode.TWO_DECIMALS
        ));

        assertEquals(0, result.annualTaxableIncome().compareTo(new BigDecimal("5000000")));
        assertEquals(0, result.annualSst().compareTo(new BigDecimal("10000")));
        assertEquals(0, result.annualTds().compareTo(new BigDecimal("945000")));
        assertEquals(0, result.totalAnnualTax().compareTo(new BigDecimal("955000")));
    }

    @Test
    void ssfEnrolledEmployee_waivesOnePercentSstBand() {
        TaxCalculationResult result = engine.calculate(new TaxCalculationInput(
                new BigDecimal("1000000"),
                new BigDecimal("100000"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                RemoteAreaCategory.NONE,
                false,
                false,
                true,
                true,
                BigDecimal.ZERO,
                12,
                FY_2083_84_SLABS,
                PayrollRoundingMode.TWO_DECIMALS
        ));

        assertEquals(0, result.annualTaxableIncome().compareTo(new BigDecimal("900000")));
        assertEquals(0, result.annualSst().compareTo(BigDecimal.ZERO));
        assertEquals(0, result.annualTds().compareTo(BigDecimal.ZERO));
        assertEquals(0, result.monthlySst().compareTo(BigDecimal.ZERO));
        assertEquals(0, result.monthlyTds().compareTo(BigDecimal.ZERO));
    }

    @Test
    void femaleRebateTenPercent_andDisabilityFiftyPercentFirstBandExemption() {
        TaxCalculationResult result = engine.calculate(new TaxCalculationInput(
                new BigDecimal("1400000"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                RemoteAreaCategory.NONE,
                true,
                true,
                false,
                true,
                BigDecimal.ZERO,
                12,
                FY_2083_84_SLABS,
                PayrollRoundingMode.TWO_DECIMALS
        ));

        assertEquals(0, result.femaleRebate().compareTo(new BigDecimal("1400")));
        assertEquals(0, result.annualSst().compareTo(new BigDecimal("12600")));
        assertEquals(0, result.annualTds().compareTo(BigDecimal.ZERO));
        assertEquals(0, result.totalAnnualTax().compareTo(new BigDecimal("12600")));
    }

    @Test
    void deductionCaps_enforcedForRetirementLifeHealthAndRemoteArea() {
        TaxCalculationResult cappedAt500k = engine.calculate(new TaxCalculationInput(
                new BigDecimal("2400000"),
                new BigDecimal("300000"),
                new BigDecimal("200000"),
                new BigDecimal("100000"),
                new BigDecimal("65000"),
                new BigDecimal("35000"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                RemoteAreaCategory.A,
                false,
                false,
                true,
                true,
                BigDecimal.ZERO,
                12,
                FY_2083_84_SLABS,
                PayrollRoundingMode.TWO_DECIMALS
        ));

        assertEquals(0, cappedAt500k.totalAllowableDeductions().compareTo(new BigDecimal("610000")));
        assertEquals(0, cappedAt500k.annualTaxableIncome().compareTo(new BigDecimal("1790000")));

        TaxCalculationResult cappedAtOneThird = engine.calculate(new TaxCalculationInput(
                new BigDecimal("900000"),
                new BigDecimal("450000"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                RemoteAreaCategory.NONE,
                false,
                false,
                true,
                true,
                BigDecimal.ZERO,
                12,
                FY_2083_84_SLABS,
                PayrollRoundingMode.TWO_DECIMALS
        ));

        assertEquals(0, cappedAtOneThird.totalAllowableDeductions().compareTo(new BigDecimal("300000")));
    }

    @Test
    void midYearRaise_adjustsMonthlyTdsUsingTaxPaidYtdAcrossRemainingMonths() {
        TaxCalculationResult result = engine.calculate(new TaxCalculationInput(
                new BigDecimal("1500000"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                RemoteAreaCategory.NONE,
                false,
                false,
                true,
                true,
                new BigDecimal("14000"),
                6,
                FY_2083_84_SLABS,
                PayrollRoundingMode.TWO_DECIMALS
        ));

        assertEquals(0, result.totalAnnualTax().compareTo(new BigDecimal("50000")));
        assertEquals(0, result.monthlySst().compareTo(BigDecimal.ZERO));
        assertEquals(0, result.monthlyTds().compareTo(new BigDecimal("6000")));
    }
}
