package com.erp.business.finance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record UnassignedControlAccountLine(
        Long voucherId,
        String voucherNumber,
        LocalDate voucherDate,
        String narration,
        String referenceNo,
        BigDecimal debitAmount,
        BigDecimal creditAmount
) {}

