package com.erp.business.finance.dto;

import com.erp.business.finance.domain.SubledgerType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ArApAgingReportResponse(
        String companyName,
        String companyPan,
        LocalDate asOfDate,
        String asOfDateNp,
        SubledgerType subledgerType,
        Long branchId,
        BigDecimal totalCurrent,
        BigDecimal totalDays1To30,
        BigDecimal totalDays31To60,
        BigDecimal totalDays61To90,
        BigDecimal totalDaysOver90,
        BigDecimal totalDays91To180,
        BigDecimal totalOver180Days,
        BigDecimal grandTotalOutstanding,
        List<SubledgerAgingItem> items
) {}

