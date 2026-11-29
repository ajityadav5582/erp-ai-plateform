package com.erp.business.finance.dto;

import com.erp.business.finance.domain.SubledgerType;
import java.math.BigDecimal;

public record JournalVoucherLineResponse(
        Long id,
        Integer lineNumber,
        Long accountId,
        String accountCode,
        String accountName,
        BigDecimal debitAmount,
        BigDecimal creditAmount,
        SubledgerType subledgerType,
        Long subledgerId,
        String subledgerName,
        String narration,
        String referenceNo
) {}

