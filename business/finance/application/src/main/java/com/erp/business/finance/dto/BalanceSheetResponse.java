package com.erp.business.finance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record BalanceSheetResponse(
        Long branchId,
        LocalDate asOfDate,
        String asOfDateNp,
        BigDecimal totalAssets,
        BigDecimal totalLiabilities,
        BigDecimal totalEquity,
        BigDecimal currentPeriodProfit,
        BigDecimal totalLiabilitiesAndEquity,
        boolean isBalanced,
        List<BalanceSheetGroupSection> assetSections,
        List<BalanceSheetGroupSection> liabilitySections,
        List<BalanceSheetGroupSection> equitySections
) {
    public BalanceSheetResponse(
            Long branchId,
            LocalDate asOfDate,
            String asOfDateNp,
            BigDecimal totalAssets,
            BigDecimal totalLiabilities,
            BigDecimal totalEquity,
            BigDecimal totalLiabilitiesAndEquity,
            boolean isBalanced,
            List<BalanceSheetGroupSection> assetSections,
            List<BalanceSheetGroupSection> liabilitySections,
            List<BalanceSheetGroupSection> equitySections
    ) {
        this(branchId, asOfDate, asOfDateNp, totalAssets, totalLiabilities, totalEquity, BigDecimal.ZERO,
                totalLiabilitiesAndEquity, isBalanced, assetSections, liabilitySections, equitySections);
    }

    public BalanceSheetResponse(
            LocalDate asOfDate,
            String asOfDateNp,
            BigDecimal totalAssets,
            BigDecimal totalLiabilities,
            BigDecimal totalEquity,
            BigDecimal totalLiabilitiesAndEquity,
            boolean isBalanced,
            List<BalanceSheetGroupSection> assetSections,
            List<BalanceSheetGroupSection> liabilitySections,
            List<BalanceSheetGroupSection> equitySections
    ) {
        this(null, asOfDate, asOfDateNp, totalAssets, totalLiabilities, totalEquity, BigDecimal.ZERO, totalLiabilitiesAndEquity, isBalanced, assetSections, liabilitySections, equitySections);
    }

    public record BalanceSheetGroupSection(
            String groupName,
            BigDecimal groupTotal,
            List<BalanceSheetAccountLine> accounts
    ) {}

    public record BalanceSheetAccountLine(
            Long accountId,
            String accountCode,
            String accountName,
            BigDecimal balance
    ) {}
}

