package com.erp.business.finance.dto;

import com.erp.business.finance.domain.SubledgerType;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record JournalVoucherLineRequest(
        @NotNull(message = "Account ID is required")
        Long accountId,
        BigDecimal debitAmount,
        BigDecimal creditAmount,
        SubledgerType subledgerType,
        Long subledgerId,
        String subledgerName,
        String narration,
        String referenceNo
) {}

