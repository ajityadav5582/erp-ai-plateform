package com.erp.business.inventory.report;

import com.erp.business.inventory.domain.StockMovement;
import com.erp.business.inventory.domain.StockMovementType;
import com.erp.business.inventory.infrastructure.persistence.StockMovementRepository;
import com.erp.business.inventory.report.dto.TvaVarianceReportResponse;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class TvaVarianceReportService {

    private final StockMovementRepository movementRepository;
    private final BusinessContextAccessor context;
    private final BranchScopeGuard branchScopeGuard;

    public TvaVarianceReportService(StockMovementRepository movementRepository,
                                    BusinessContextAccessor context,
                                    BranchScopeGuard branchScopeGuard) {
        this.movementRepository = movementRepository;
        this.context = context;
        this.branchScopeGuard = branchScopeGuard;
    }

    public TvaVarianceReportResponse generate(Long branchId, Long warehouseId, Long fiscalYearId,
                                            Instant fromDate, Instant toDate, Long categoryId, boolean onlyWithVariance) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        if (branchScopeGuard != null && branchId != null) {
            branchScopeGuard.verifyBranchOwnership(tenantId, companyId, branchId);
        }

        List<StockMovement> movements = movementRepository
                .findByTenantIdAndCompanyIdAndBranchIdAndFiscalYearId(tenantId, companyId, branchId, fiscalYearId);

        // group by itemId
        Map<Long, List<StockMovement>> byItem = new LinkedHashMap<>();
        for (StockMovement m : movements) {
            if (warehouseId != null && !warehouseId.equals(m.getWarehouseId())) continue;
            if (m.getMovementDate() == null) continue;
            if (m.getMovementDate().isBefore(fromDate) || m.getMovementDate().isAfter(toDate)) {
                // opening only before fromDate; still track for opening
            }
            byItem.computeIfAbsent(m.getItemId(), k -> new ArrayList<>()).add(m);
        }

        List<TvaVarianceReportResponse.TvaVarianceLineDto> lines = new ArrayList<>();
        for (Map.Entry<Long, List<StockMovement>> e : byItem.entrySet()) {
            Long itemId = e.getKey();
            List<StockMovement> ms = e.getValue();
            BigDecimal opening = BigDecimal.ZERO;
            BigDecimal purchases = BigDecimal.ZERO;
            BigDecimal pos = BigDecimal.ZERO;
            BigDecimal posReturn = BigDecimal.ZERO;
            BigDecimal prep = BigDecimal.ZERO;
            BigDecimal wastage = BigDecimal.ZERO;
            BigDecimal shrinkage = BigDecimal.ZERO;
            for (StockMovement m : ms) {
                Instant d = m.getMovementDate();
                BigDecimal signed = m.getSignedQuantity() != null ? m.getSignedQuantity() : BigDecimal.ZERO;
                if (d.isBefore(fromDate)) {
                    opening = opening.add(signed);
                    continue;
                }
                if (d.isAfter(toDate)) continue;
                String rt = m.getReferenceType();
                if (m.getMovementType() == StockMovementType.IN
                        && !"POS_RECIPE_RETURN".equals(rt) && !"BATCH_PREP_PRODUCE".equals(rt)) {
                    purchases = purchases.add(signed.abs());
                }
                if ("POS_RECIPE".equals(rt)) {
                    pos = pos.add(signed.abs());
                }
                if ("POS_RECIPE_RETURN".equals(rt)) {
                    posReturn = posReturn.add(signed.abs());
                }
                if ("BATCH_PREP_CONSUME".equals(rt)) {
                    prep = prep.add(signed.abs());
                }
                if ("KITCHEN_WASTAGE".equals(rt)) {
                    wastage = wastage.add(signed.abs());
                }
                if (rt != null && (rt.equals("STOCK_ADJUSTMENT") || rt.equals("CYCLE_COUNT") || rt.equals("STOCK_COUNT"))) {
                    shrinkage = shrinkage.add(signed.negate());
                }
            }
            BigDecimal theoreticalPos = pos.subtract(posReturn);
            BigDecimal theoreticalPrep = prep;
            BigDecimal theoreticalUsage = theoreticalPos.add(theoreticalPrep);
            BigDecimal recordedWastage = wastage;
            BigDecimal actualShrinkage = shrinkage;
            BigDecimal closing = opening.add(purchases).subtract(theoreticalUsage).subtract(recordedWastage).subtract(actualShrinkage);
            BigDecimal actualUsage = theoreticalUsage.add(recordedWastage).add(actualShrinkage);
            BigDecimal totalVariance = actualUsage.subtract(theoreticalUsage);
            BigDecimal unexplained = actualShrinkage;
            BigDecimal unitCost = BigDecimal.ZERO; // fallback
            BigDecimal theoreticalCost = theoreticalUsage.multiply(unitCost);
            BigDecimal actualCost = actualUsage.multiply(unitCost);
            BigDecimal recordedWastageCost = recordedWastage.multiply(unitCost);
            BigDecimal unexplainedCost = unexplained.multiply(unitCost);
            BigDecimal totalVarianceCost = totalVariance.multiply(unitCost);
            BigDecimal variancePercent = theoreticalUsage.compareTo(BigDecimal.ZERO) == 0
                    ? BigDecimal.ZERO
                    : totalVariance.divide(theoreticalUsage, 4, java.math.RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100));

            lines.add(new TvaVarianceReportResponse.TvaVarianceLineDto(
                    itemId, null, null, null, null,
                    opening, purchases, theoreticalPos, theoreticalPrep, theoreticalUsage,
                    recordedWastage, actualShrinkage, closing, actualUsage,
                    totalVariance, unexplained, variancePercent, unitCost,
                    theoreticalCost, actualCost, recordedWastageCost, unexplainedCost, totalVarianceCost));
        }

        if (onlyWithVariance) { lines.removeIf(l -> l.totalVarianceQty().compareTo(java.math.BigDecimal.ZERO) == 0); }
        lines.sort((a, b) -> b.totalVarianceCost().abs().compareTo(a.totalVarianceCost().abs()));

        BigDecimal totalTheoreticalCost = lines.stream().map(TvaVarianceReportResponse.TvaVarianceLineDto::theoreticalCost).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalActualCost = lines.stream().map(TvaVarianceReportResponse.TvaVarianceLineDto::actualCost).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalWastageCost = lines.stream().map(TvaVarianceReportResponse.TvaVarianceLineDto::recordedWastageCost).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalUnexplainedCost = lines.stream().map(TvaVarianceReportResponse.TvaVarianceLineDto::unexplainedVarianceCost).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal overallVariancePercent = totalTheoreticalCost.compareTo(BigDecimal.ZERO) == 0
                ? BigDecimal.ZERO
                : totalUnexplainedCost.divide(totalTheoreticalCost, 4, java.math.RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100));

        return new TvaVarianceReportResponse(branchId, null, warehouseId, fiscalYearId,
                fromDate, toDate, "NPR", totalTheoreticalCost, totalActualCost,
                totalWastageCost, totalUnexplainedCost, overallVariancePercent, lines);
    }
}
