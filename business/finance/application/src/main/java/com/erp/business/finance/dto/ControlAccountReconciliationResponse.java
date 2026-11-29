package com.erp.business.finance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ControlAccountReconciliationResponse(
        String accountType,
        Long controlAccountId,
        String controlAccountCode,
        String controlAccountName,
        LocalDate asOfDate,
        String asOfDateNp,
        BigDecimal glControlAccountBalance,
        BigDecimal subledgerTotalBalance,
        BigDecimal unassignedEntriesTotal,
        BigDecimal variance,
        boolean isReconciled,
        List<SubledgerBalanceSummary> subledgerBreakdown,
        List<UnassignedControlAccountLine> unassignedEntries
) {}

