package com.erp.business.finance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SubledgerStatementLineResponse(
        Long voucherId,
        String voucherNumber,
        String voucherType,
        LocalDate voucherDate,
        String voucherDateNp,
        String accountCode,
        String accountName,
        String narration,
        String referenceNo,
        BigDecimal debit,
        BigDecimal credit,
        BigDecimal runningBalance
) {}

