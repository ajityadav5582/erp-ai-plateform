package com.erp.business.finance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Statutory Bank Reconciliation Statement (BRS - बैंक हिसाब मिलान प्रतिवेदन).
 *
 * Formula per standard accounting:
 * Expected Bank Balance = GL Balance - Uncleared Deposits + Unpresented Cheques
 */
public record BankReconciliationStatementResponse(
        Long accountId,
        String accountCode,
        String accountName,
        String currency,
        LocalDate asOfDate,
        String asOfDateNp,
        BigDecimal glBookBalance,
        BigDecimal totalUnclearedDeposits,
        BigDecimal totalUnclearedCheques,
        BigDecimal expectedBankBalance,
        int unclearedDepositsCount,
        int unclearedChequesCount,
        int reconciledCount,
        List<BankReconciliationLineResponse> lines
) {}

