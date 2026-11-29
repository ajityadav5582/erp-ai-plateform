package com.erp.business.finance.dto;

import java.math.BigDecimal;
import java.util.List;

public record SubledgerAgingItem(
        Long subledgerId,
        String subledgerCode,
        String subledgerName,
        String taxId,
        String phone,
        BigDecimal currentAmount,
        BigDecimal days1To30,
        BigDecimal days31To60,
        BigDecimal days61To90,
        BigDecimal daysOver90,
        BigDecimal totalOutstanding,
        List<AgedDocumentItem> documents
) {}

