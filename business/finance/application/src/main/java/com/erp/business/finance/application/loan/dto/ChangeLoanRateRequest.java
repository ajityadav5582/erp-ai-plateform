package com.erp.business.finance.application.loan.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ChangeLoanRateRequest(
        @NotNull(message = "Effective date is required") LocalDate effectiveDate,
        @DecimalMin(value = "0.00", message = "Base rate cannot be negative") BigDecimal baseRate,
        @DecimalMin(value = "0.00", message = "Premium rate cannot be negative") BigDecimal premiumRate,
        @DecimalMin(value = "0.00", message = "Annual interest rate cannot be negative") BigDecimal annualInterestRate,
        @Size(max = 300) String reason
) {
}
