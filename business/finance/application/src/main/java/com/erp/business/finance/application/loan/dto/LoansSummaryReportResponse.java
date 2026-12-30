package com.erp.business.finance.application.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record LoansSummaryReportResponse(
        Long fiscalYearId,
        String fiscalYearCode,
        LocalDate fromDate,
        LocalDate toDate,
        BigDecimal totalOpeningBalance,
        BigDecimal totalReceived,
        BigDecimal totalPrincipalRepaid,
        BigDecimal totalInterest,
        BigDecimal totalTds,
        BigDecimal totalClosingBalance,
        BigDecimal totalShortTerm,
        BigDecimal totalLongTerm,
        List<LoansReportRowResponse> rows
) {
}
