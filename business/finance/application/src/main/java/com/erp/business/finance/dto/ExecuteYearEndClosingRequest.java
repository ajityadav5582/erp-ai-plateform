package com.erp.business.finance.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * Request payload to finalize year-end closing and transfer profit/loss to retained earnings.
 */
public record ExecuteYearEndClosingRequest(
        @NotNull(message = "Fiscal year ID is required (आर्थिक वर्ष आवश्यक छ)")
        Long fiscalYearId,

        Long nextFiscalYearId,

        LocalDate closingDate,

        String narration
) {}

