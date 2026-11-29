package com.erp.business.finance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record GeneralLedgerLineResponse(
        Long voucherId,
        String voucherNumber,
        String voucherType,
        LocalDate voucherDate,
        String voucherDateNp,
        String narration,
        String referenceNo,
        String subledgerName,
        BigDecimal debitAmount,
        BigDecimal creditAmount,
        BigDecimal runningBalance
) {}

