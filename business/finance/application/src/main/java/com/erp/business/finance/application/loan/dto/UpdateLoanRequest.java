package com.erp.business.finance.application.loan.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record UpdateLoanRequest(
        @Size(max = 200) String lenderName,
        @Size(max = 30) String lenderPan,
        @Size(max = 1000) String notes,
        @DecimalMin(value = "0.00", message = "Sanctioned limit cannot be negative") BigDecimal sanctionedLimit,
        LocalDate firstDueDate,
        @Min(value = 0, message = "Tenure months cannot be negative") Integer tenureMonths,
        Boolean withholdTdsOnInterest,
        @DecimalMin(value = "0.00", message = "TDS rate cannot be negative") BigDecimal tdsRate
) {
}
