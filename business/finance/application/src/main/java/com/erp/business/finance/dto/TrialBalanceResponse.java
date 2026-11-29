package com.erp.business.finance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record TrialBalanceResponse(
        Long branchId,
        LocalDate asOfDate,
        String asOfDateNp,
        BigDecimal totalDebit,
        BigDecimal totalCredit,
        boolean isBalanced,
        List<TrialBalanceLineResponse> lines
) {
    public TrialBalanceResponse(LocalDate asOfDate, String asOfDateNp, BigDecimal totalDebit, BigDecimal totalCredit, boolean isBalanced, List<TrialBalanceLineResponse> lines) {
        this(null, asOfDate, asOfDateNp, totalDebit, totalCredit, isBalanced, lines);
    }
}

