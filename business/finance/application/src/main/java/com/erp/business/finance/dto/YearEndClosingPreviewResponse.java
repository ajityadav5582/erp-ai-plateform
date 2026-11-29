package com.erp.business.finance.dto;

import com.erp.business.finance.domain.AccountRootType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Preview summary for year-end closing (आर्थिक वर्ष अन्त्य हिसाब मिलान).
 */
public record YearEndClosingPreviewResponse(
        Long fiscalYearId,
        String fiscalYearCode,
        String fiscalYearName,
        LocalDate startDate,
        LocalDate endDate,
        String startDateNp,
        String endDateNp,
        BigDecimal totalRevenue,
        BigDecimal totalExpense,
        BigDecimal netProfitOrLoss,
        boolean isProfit,
        Long retainedEarningsAccountId,
        String retainedEarningsAccountCode,
        String retainedEarningsAccountName,
        List<AccountClosingLine> nominalAccountsToClose,
        List<AccountRolloverLine> balanceSheetAccountsToRoll,
        long draftVoucherCount,
        boolean canClose,
        List<String> warnings
) {
    public record AccountClosingLine(
            Long accountId,
            String accountCode,
            String accountName,
            AccountRootType rootType,
            BigDecimal currentBalance,
            String closingAction, // "DEBIT" or "CREDIT"
            BigDecimal closingAmount
    ) {}

    public record AccountRolloverLine(
            Long accountId,
            String accountCode,
            String accountName,
            AccountRootType rootType,
            BigDecimal currentOpeningBalance,
            BigDecimal closingBalance,
            BigDecimal newOpeningBalance
    ) {}
}

