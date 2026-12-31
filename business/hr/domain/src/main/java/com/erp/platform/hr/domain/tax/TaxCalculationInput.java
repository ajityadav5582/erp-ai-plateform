package com.erp.platform.hr.domain.tax;

import java.math.BigDecimal;
import java.util.List;

public record TaxCalculationInput(
        BigDecimal annualGrossAssessableIncome,
        BigDecimal annualSsfContribution,
        BigDecimal annualEpfContribution,
        BigDecimal annualCitContribution,
        BigDecimal annualLifeInsurancePremium,
        BigDecimal annualHealthInsurancePremium,
        BigDecimal annualDonation,
        BigDecimal annualChildEducationExpense,
        RemoteAreaCategory remoteAreaCategory,
        boolean isFemale,
        boolean isDisabled,
        boolean isSsfEnrolled,
        boolean autoWaiveSstForSsf,
        BigDecimal taxPaidYtd,
        int remainingMonthsInFiscalYear,
        List<TaxSlabRule> slabs,
        PayrollRoundingMode roundingMode
) {
    public TaxCalculationInput(
            BigDecimal annualGrossAssessableIncome,
            BigDecimal annualSsfContribution,
            BigDecimal annualEpfContribution,
            BigDecimal annualCitContribution,
            BigDecimal annualLifeInsurancePremium,
            BigDecimal annualHealthInsurancePremium,
            BigDecimal annualDonation,
            BigDecimal annualChildEducationExpense,
            RemoteAreaCategory remoteAreaCategory,
            boolean isFemale,
            boolean isDisabled,
            boolean isSsfEnrolled,
            boolean autoWaiveSstForSsf,
            BigDecimal taxPaidYtd,
            int remainingMonthsInFiscalYear,
            List<TaxSlabRule> slabs
    ) {
        this(
                annualGrossAssessableIncome,
                annualSsfContribution,
                annualEpfContribution,
                annualCitContribution,
                annualLifeInsurancePremium,
                annualHealthInsurancePremium,
                annualDonation,
                annualChildEducationExpense,
                remoteAreaCategory,
                isFemale,
                isDisabled,
                isSsfEnrolled,
                autoWaiveSstForSsf,
                taxPaidYtd,
                remainingMonthsInFiscalYear,
                slabs,
                PayrollRoundingMode.TWO_DECIMALS
        );
    }
}
