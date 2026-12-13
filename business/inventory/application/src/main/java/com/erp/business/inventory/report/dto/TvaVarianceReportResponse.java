package com.erp.business.inventory.report.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record TvaVarianceReportResponse(
        Long branchId, String branchName, Long warehouseId, Long fiscalYearId,
        Instant fromDate, Instant toDate, String currencyCode,
        BigDecimal totalTheoreticalCost, BigDecimal totalActualCost,
        BigDecimal totalRecordedWastageCost, BigDecimal totalUnexplainedVarianceCost,
        BigDecimal overallVariancePercent, List<TvaVarianceLineDto> lines) {
    public record TvaVarianceLineDto(
            Long itemId, String itemCode, String itemName, String categoryName, String baseUomCode,
            BigDecimal openingQty, BigDecimal purchasesInQty, BigDecimal theoreticalPosQty,
            BigDecimal theoreticalPrepQty, BigDecimal theoreticalUsageQty, BigDecimal recordedWastageQty,
            BigDecimal actualShrinkageQty, BigDecimal closingQty, BigDecimal actualUsageQty,
            BigDecimal totalVarianceQty, BigDecimal unexplainedVarianceQty, BigDecimal variancePercent,
            BigDecimal unitCost, BigDecimal theoreticalCost, BigDecimal actualCost,
            BigDecimal recordedWastageCost, BigDecimal unexplainedVarianceCost, BigDecimal totalVarianceCost) {}
}
