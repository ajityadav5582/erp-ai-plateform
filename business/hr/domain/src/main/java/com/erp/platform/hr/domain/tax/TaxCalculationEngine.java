package com.erp.platform.hr.domain.tax;

import com.erp.business.hr.domain.exception.HrValidationException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Pure, stateless Nepal Income Tax (SST/TDS) calculator supporting configurable
 * fiscal-year slab schedules, retirement/insurance caps, remote area exemption,
 * disability first-band expansion, SSF 1% SST waiver, female 10% rebate, and
 * YTD mid-year tax recalculation. Zero Spring or JPA dependencies.
 */
public final class TaxCalculationEngine {

    private static final int SCALE = 4;
    private static final BigDecimal ZERO = scale(BigDecimal.ZERO);
    private static final BigDecimal HUNDRED = new BigDecimal("100.0000");
    private static final BigDecimal MAX_RETIREMENT_DEDUCTION = new BigDecimal("500000.0000");
    private static final BigDecimal MAX_LIFE_INSURANCE = new BigDecimal("40000.0000");
    private static final BigDecimal MAX_HEALTH_INSURANCE = new BigDecimal("20000.0000");
    private static final BigDecimal FEMALE_REBATE_RATE = new BigDecimal("0.10");
    private static final BigDecimal DISABILITY_FIRST_BAND_BOOST = new BigDecimal("0.50");

    public TaxCalculationResult calculate(TaxCalculationInput input) {
        if (input == null) {
            throw new HrValidationException("Tax calculation input must not be null");
        }
        if (input.remainingMonthsInFiscalYear() < 1 || input.remainingMonthsInFiscalYear() > 12) {
            throw new HrValidationException("remainingMonthsInFiscalYear must be between 1 and 12");
        }
        List<TaxSlabRule> rawSlabs = input.slabs();
        if (rawSlabs == null || rawSlabs.isEmpty()) {
            throw new HrValidationException("At least one tax slab rule is required");
        }

        BigDecimal annualGross = nonNeg(input.annualGrossAssessableIncome());
        BigDecimal totalRetirementActual = nonNeg(input.annualSsfContribution())
                .add(nonNeg(input.annualEpfContribution()))
                .add(nonNeg(input.annualCitContribution()));
        BigDecimal oneThirdIncome = annualGross.divide(BigDecimal.valueOf(3L), SCALE, RoundingMode.HALF_UP);
        BigDecimal allowableRetirement = minOf(oneThirdIncome, totalRetirementActual, MAX_RETIREMENT_DEDUCTION);

        BigDecimal allowableLifeIns = minOf(nonNeg(input.annualLifeInsurancePremium()), MAX_LIFE_INSURANCE);
        BigDecimal allowableHealthIns = minOf(nonNeg(input.annualHealthInsurancePremium()), MAX_HEALTH_INSURANCE);
        BigDecimal remoteExemption = input.remoteAreaCategory() != null
                ? scale(input.remoteAreaCategory().annualExemption())
                : ZERO;
        BigDecimal donation = nonNeg(input.annualDonation());
        BigDecimal childEducation = nonNeg(input.annualChildEducationExpense());

        BigDecimal rawDeductions = scale(
                allowableRetirement
                        .add(allowableLifeIns)
                        .add(allowableHealthIns)
                        .add(remoteExemption)
                        .add(donation)
                        .add(childEducation)
        );
        BigDecimal totalAllowableDeductions = rawDeductions.min(annualGross);
        BigDecimal annualTaxableIncome = scale(annualGross.subtract(totalAllowableDeductions).max(BigDecimal.ZERO));

        List<TaxSlabRule> sortedSlabs = rawSlabs.stream()
                .sorted(Comparator.comparingInt(TaxSlabRule::sortOrder))
                .toList();
        List<TaxSlabRule> effectiveSlabs = applyDisabilityAdjustment(sortedSlabs, input.isDisabled());

        BigDecimal grossSst = ZERO;
        BigDecimal grossTds = ZERO;

        for (TaxSlabRule slab : effectiveSlabs) {
            BigDecimal taxableInBand = taxableInBand(annualTaxableIncome, slab);
            if (taxableInBand.signum() <= 0) {
                continue;
            }
            BigDecimal effectiveRate = nonNeg(slab.taxRate());
            if (slab.isSstBand() && input.isSsfEnrolled() && input.autoWaiveSstForSsf()) {
                effectiveRate = ZERO;
            }
            BigDecimal bandTax = taxableInBand.multiply(effectiveRate).divide(HUNDRED, SCALE, RoundingMode.HALF_UP);
            if (slab.isSstBand()) {
                grossSst = grossSst.add(bandTax);
            } else {
                grossTds = grossTds.add(bandTax);
            }
        }

        BigDecimal grossAnnualTax = scale(grossSst.add(grossTds));
        BigDecimal femaleRebate = ZERO;
        BigDecimal netSst = scale(grossSst);
        BigDecimal netTds = scale(grossTds);

        if (input.isFemale() && grossAnnualTax.signum() > 0) {
            femaleRebate = grossAnnualTax.multiply(FEMALE_REBATE_RATE).setScale(SCALE, RoundingMode.HALF_UP);
            BigDecimal netTotalAfterRebate = scale(grossAnnualTax.subtract(femaleRebate));
            if (grossSst.signum() == 0) {
                netSst = ZERO;
                netTds = netTotalAfterRebate;
            } else if (grossTds.signum() == 0) {
                netSst = netTotalAfterRebate;
                netTds = ZERO;
            } else {
                BigDecimal rebatedSst = grossSst.multiply(BigDecimal.ONE.subtract(FEMALE_REBATE_RATE))
                        .setScale(SCALE, RoundingMode.HALF_UP);
                netSst = rebatedSst;
                netTds = scale(netTotalAfterRebate.subtract(rebatedSst));
            }
        }

        BigDecimal totalAnnualTax = scale(netSst.add(netTds));
        BigDecimal taxPaidYtd = nonNeg(input.taxPaidYtd());
        BigDecimal remainingAnnualTax = scale(totalAnnualTax.subtract(taxPaidYtd).max(BigDecimal.ZERO));

        PayrollRoundingMode roundingMode = input.roundingMode() != null
                ? input.roundingMode()
                : PayrollRoundingMode.TWO_DECIMALS;
        BigDecimal remainingMonths = BigDecimal.valueOf(input.remainingMonthsInFiscalYear());
        BigDecimal monthlyTotal = roundingMode.round(
                remainingAnnualTax.divide(remainingMonths, SCALE, RoundingMode.HALF_UP)
        );

        BigDecimal monthlySst;
        BigDecimal monthlyTds;
        if (totalAnnualTax.signum() == 0 || remainingAnnualTax.signum() == 0) {
            monthlySst = scale(BigDecimal.ZERO);
            monthlyTds = scale(BigDecimal.ZERO);
        } else if (netSst.signum() == 0) {
            monthlySst = scale(BigDecimal.ZERO);
            monthlyTds = monthlyTotal;
        } else if (netTds.signum() == 0) {
            monthlySst = monthlyTotal;
            monthlyTds = scale(BigDecimal.ZERO);
        } else {
            BigDecimal rawMonthlySst = remainingAnnualTax.multiply(netSst)
                    .divide(totalAnnualTax, SCALE, RoundingMode.HALF_UP)
                    .divide(remainingMonths, SCALE, RoundingMode.HALF_UP);
            monthlySst = roundingMode.round(rawMonthlySst);
            monthlyTds = scale(monthlyTotal.subtract(monthlySst).max(BigDecimal.ZERO));
        }

        return new TaxCalculationResult(
                totalAllowableDeductions,
                annualTaxableIncome,
                netSst,
                netTds,
                femaleRebate,
                totalAnnualTax,
                monthlySst,
                monthlyTds
        );
    }

    private static List<TaxSlabRule> applyDisabilityAdjustment(List<TaxSlabRule> sortedSlabs, boolean isDisabled) {
        if (!isDisabled) {
            return sortedSlabs;
        }
        BigDecimal shift = ZERO;
        boolean boostedFirstBand = false;
        List<TaxSlabRule> adjusted = new ArrayList<>(sortedSlabs.size());
        for (TaxSlabRule slab : sortedSlabs) {
            BigDecimal min = nonNeg(slab.minAmount());
            BigDecimal max = slab.maxAmount() != null ? nonNeg(slab.maxAmount()) : null;
            if (!boostedFirstBand && slab.isSstBand() && max != null) {
                BigDecimal bandWidth = max.subtract(min).max(BigDecimal.ZERO);
                shift = bandWidth.multiply(DISABILITY_FIRST_BAND_BOOST).setScale(SCALE, RoundingMode.HALF_UP);
                adjusted.add(new TaxSlabRule(min, max.add(shift), slab.taxRate(), true, slab.sortOrder()));
                boostedFirstBand = true;
            } else {
                BigDecimal newMin = min.add(shift);
                BigDecimal newMax = max != null ? max.add(shift) : null;
                adjusted.add(new TaxSlabRule(newMin, newMax, slab.taxRate(), slab.isSstBand(), slab.sortOrder()));
            }
        }
        return adjusted;
    }

    private static BigDecimal taxableInBand(BigDecimal taxableIncome, TaxSlabRule slab) {
        BigDecimal min = nonNeg(slab.minAmount());
        if (taxableIncome.compareTo(min) <= 0) {
            return ZERO;
        }
        BigDecimal upperBound = slab.maxAmount() != null ? taxableIncome.min(nonNeg(slab.maxAmount())) : taxableIncome;
        return scale(upperBound.subtract(min).max(ZERO));
    }

    private static BigDecimal minOf(BigDecimal... values) {
        BigDecimal min = values[0];
        for (int i = 1; i < values.length; i++) {
            if (values[i].compareTo(min) < 0) {
                min = values[i];
            }
        }
        return scale(min);
    }

    private static BigDecimal nonNeg(BigDecimal value) {
        return value == null || value.signum() < 0 ? ZERO : scale(value);
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(SCALE, RoundingMode.HALF_UP);
    }
}
