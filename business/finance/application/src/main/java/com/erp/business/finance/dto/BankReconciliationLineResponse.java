package com.erp.business.finance.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Line item in the Bank Reconciliation Statement.
 */
public record BankReconciliationLineResponse(
        Long lineId,
        Long voucherId,
        String voucherNumber,
        LocalDate voucherDate,
        String voucherDateNp,
        String narration,
        String referenceNo,
        BigDecimal debitAmount,
        BigDecimal creditAmount,
        boolean isReconciled,
        LocalDate clearedAt,
        String bankReference,
        String reconciledBy,
        Instant reconciledAt
) {}

