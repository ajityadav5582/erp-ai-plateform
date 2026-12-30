package com.erp.business.finance.application.loan.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public record BookYearEndInterestRequest(
        @NotNull(message = "Fiscal year ID is required") Long fiscalYearId,
        List<Long> loanIds
) {
}
