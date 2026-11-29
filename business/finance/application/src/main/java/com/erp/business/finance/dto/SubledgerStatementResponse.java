package com.erp.business.finance.dto;

import com.erp.business.finance.domain.SubledgerType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record SubledgerStatementResponse(
        SubledgerType subledgerType,
        Long subledgerId,
        String subledgerName,
        Long accountId,
        String accountCode,
        String accountName,
        Long branchId,
        LocalDate fromDate,
        LocalDate toDate,
        BigDecimal openingBalance,
        BigDecimal totalDebit,
        BigDecimal totalCredit,
        BigDecimal closingBalance,
        List<SubledgerStatementLineResponse> entries
) {}

