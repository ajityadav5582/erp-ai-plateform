package com.erp.business.finance.dto;

import com.erp.business.finance.domain.AccountRootType;
import java.math.BigDecimal;

public record TrialBalanceLineResponse(
        Long accountId,
        String accountCode,
        String accountName,
        String accountGroupName,
        AccountRootType rootType,
        BigDecimal debitAmount,
        BigDecimal creditAmount
) {}

