package com.erp.business.finance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ProfitLossResponse(
        Long branchId,
        LocalDate fromDate,
        LocalDate toDate,
        BigDecimal totalRevenue,
        BigDecimal totalCogs,
        BigDecimal grossProfit,
        BigDecimal totalOperatingExpenses,
        BigDecimal netOperatingIncome,
        BigDecimal netProfitOrLoss,
        List<FinancialReportAccountLine> revenueLines,
        List<FinancialReportAccountLine> cogsLines,
        List<FinancialReportAccountLine> expenseLines
) {
    public ProfitLossResponse(
            LocalDate fromDate,
            LocalDate toDate,
            BigDecimal totalRevenue,
            BigDecimal totalCogs,
            BigDecimal grossProfit,
            BigDecimal totalOperatingExpenses,
            BigDecimal netOperatingIncome,
            BigDecimal netProfitOrLoss,
            List<FinancialReportAccountLine> revenueLines,
            List<FinancialReportAccountLine> cogsLines,
            List<FinancialReportAccountLine> expenseLines
    ) {
        this(null, fromDate, toDate, totalRevenue, totalCogs, grossProfit, totalOperatingExpenses, netOperatingIncome, netProfitOrLoss, revenueLines, cogsLines, expenseLines);
    }

    public record FinancialReportAccountLine(
            Long accountId,
            String accountCode,
            String accountName,
            String groupName,
            BigDecimal amount
    ) {}
}

