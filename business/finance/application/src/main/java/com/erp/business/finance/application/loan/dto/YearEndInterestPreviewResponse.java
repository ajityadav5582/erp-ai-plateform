package com.erp.business.finance.application.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record YearEndInterestPreviewResponse(
        Long fiscalYearId,
        String fiscalYearCode,
        LocalDate periodEndDate,
        LocalDate reversalDate,
        BigDecimal totalAccruedInterest,
        int pendingCount,
        int bookedCount,
        List<YearEndInterestItemResponse> items
) {
}
