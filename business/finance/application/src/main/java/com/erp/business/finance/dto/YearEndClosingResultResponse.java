package com.erp.business.finance.dto;

import java.math.BigDecimal;

/**
 * Result returned after successfully executing year-end closing.
 */
public record YearEndClosingResultResponse(
        Long closingVoucherId,
        String closingVoucherNumber,
        BigDecimal netProfitOrLoss,
        boolean isProfit,
        String retainedEarningsAccountCode,
        int nominalAccountsClosedCount,
        int balanceSheetAccountsRolledCount,
        String closedFiscalYearCode,
        String activatedFiscalYearCode,
        String message
) {}

