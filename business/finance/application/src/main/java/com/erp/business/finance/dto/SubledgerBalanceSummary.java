package com.erp.business.finance.dto;

import java.math.BigDecimal;

public record SubledgerBalanceSummary(
        Long subledgerId,
        String subledgerName,
        BigDecimal totalDebit,
        BigDecimal totalCredit,
        BigDecimal netBalance,
        int transactionCount
) {}

