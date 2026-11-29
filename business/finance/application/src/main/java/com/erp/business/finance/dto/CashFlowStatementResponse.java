package com.erp.business.finance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Statutory Cash Flow Statement Response conforming to Nepalese Accounting Standard 7
 * (NAS 7 / NFRS - नगद प्रवाह विवरण).
 * Categorizes cash and cash-equivalent flows into:
 * 1. Operating Activities (सञ्चालन क्रियाकलापहरू)
 * 2. Investing Activities (लगानी क्रियाकलापहरू)
 * 3. Financing Activities (वित्तीय क्रियाकलापहरू)
 * Reconciles Opening and Closing balances for all cash & bank accounts.
 */
public record CashFlowStatementResponse(
        Long branchId,
        LocalDate fromDate,
        LocalDate toDate,
        String fromDateNepali,
        String toDateNepali,

        // High-level cash flow summary
        BigDecimal netOperatingCashFlow,
        BigDecimal netInvestingCashFlow,
        BigDecimal netFinancingCashFlow,
        BigDecimal netCashFlow,
        BigDecimal openingCashBalance,
        BigDecimal closingCashBalance,
        boolean isReconciled,

        // Three standard statutory activities
        CashFlowSection operatingActivities,
        CashFlowSection investingActivities,
        CashFlowSection financingActivities,

        // Account-wise cash and bank reconciliation
        List<CashAccountBreakdown> cashAccounts
) {
    public CashFlowStatementResponse(
            LocalDate fromDate,
            LocalDate toDate,
            String fromDateNepali,
            String toDateNepali,
            BigDecimal netOperatingCashFlow,
            BigDecimal netInvestingCashFlow,
            BigDecimal netFinancingCashFlow,
            BigDecimal netCashFlow,
            BigDecimal openingCashBalance,
            BigDecimal closingCashBalance,
            boolean isReconciled,
            CashFlowSection operatingActivities,
            CashFlowSection investingActivities,
            CashFlowSection financingActivities,
            List<CashAccountBreakdown> cashAccounts
    ) {
        this(null, fromDate, toDate, fromDateNepali, toDateNepali, netOperatingCashFlow, netInvestingCashFlow, netFinancingCashFlow, netCashFlow, openingCashBalance, closingCashBalance, isReconciled, operatingActivities, investingActivities, financingActivities, cashAccounts);
    }

    public record CashFlowSection(
            String title,
            String titleNepali,
            BigDecimal totalAmount,
            List<CashFlowLine> lines
    ) {}

    public record CashFlowLine(
            String description,
            String descriptionNepali,
            BigDecimal amount,
            String flowType // INFLOW / OUTFLOW
    ) {}

    public record CashAccountBreakdown(
            Long accountId,
            String accountCode,
            String accountName,
            String accountNameNepali,
            BigDecimal openingBalance,
            BigDecimal totalInflow,
            BigDecimal totalOutflow,
            BigDecimal closingBalance
    ) {}
}

