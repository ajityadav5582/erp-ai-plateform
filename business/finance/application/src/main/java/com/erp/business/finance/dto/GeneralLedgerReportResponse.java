package com.erp.business.finance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record GeneralLedgerReportResponse(
        Long branchId,
        Long accountId,
        String accountCode,
        String accountName,
        String rootType,
        String currency,
        LocalDate fromDate,
        LocalDate toDate,
        BigDecimal openingBalance,
        BigDecimal totalDebit,
        BigDecimal totalCredit,
        BigDecimal closingBalance,
        List<GeneralLedgerLineResponse> entries
) {
    public GeneralLedgerReportResponse(
            Long accountId,
            String accountCode,
            String accountName,
            String rootType,
            String currency,
            LocalDate fromDate,
            LocalDate toDate,
            BigDecimal openingBalance,
            BigDecimal totalDebit,
            BigDecimal totalCredit,
            BigDecimal closingBalance,
            List<GeneralLedgerLineResponse> entries
    ) {
        this(null, accountId, accountCode, accountName, rootType, currency, fromDate, toDate, openingBalance, totalDebit, totalCredit, closingBalance, entries);
    }
}

