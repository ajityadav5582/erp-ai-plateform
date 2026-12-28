package com.erp.business.inventory.batch.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ExpiryReportResponse(
        int daysHorizon,
        LocalDate asOfDate,
        int expiredCount,
        int expiringSoonCount,
        BigDecimal totalAtRiskValue,
        List<ItemBatchResponse> rows
) {
}
