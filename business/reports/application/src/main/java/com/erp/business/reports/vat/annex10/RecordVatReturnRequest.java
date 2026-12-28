package com.erp.business.reports.vat.annex10;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Payload for recording an officially filed monthly Nepal IRD VAT return (Annex 10).
 */
public record RecordVatReturnRequest(
        Long fiscalYearId,

        @NotNull(message = "BS year is required")
        @Min(value = 2000, message = "BS year must be >= 2000")
        @Max(value = 2090, message = "BS year must be <= 2090")
        Integer bsYear,

        @NotNull(message = "BS month is required")
        @Min(value = 1, message = "BS month must be between 1 and 12")
        @Max(value = 12, message = "BS month must be between 1 and 12")
        Integer bsMonth,

        @NotBlank(message = "IRD submission number is required")
        @Size(max = 100, message = "Submission number must not exceed 100 characters")
        String submissionNumber,

        @NotNull(message = "Filed date is required")
        LocalDate filedDate,

        @DecimalMin(value = "0.00", message = "Output VAT cannot be negative")
        BigDecimal outputVat,

        @DecimalMin(value = "0.00", message = "Input VAT cannot be negative")
        BigDecimal inputVat,

        BigDecimal netVatPayable,

        @Size(max = 2000, message = "Notes must not exceed 2000 characters")
        String notes
) {
}
