package com.erp.business.inventory.report;

import com.erp.business.inventory.domain.StockMovement;
import com.erp.business.inventory.domain.StockMovementType;
import com.erp.business.inventory.infrastructure.persistence.StockMovementRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.StockBalanceRepository;
import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.StockBalance;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.report.dto.TvaVarianceReportResponse;
import com.erp.business.inventory.warehouse.exception.WarehouseNotFoundException;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class TvaVarianceReportService {

    private final StockMovementRepository movementRepository;
    private final ItemRepository itemRepository;
    private final StockBalanceRepository stockBalanceRepository;
    private final BusinessContextAccessor context;
    private final BranchScopeGuard branchScopeGuard;
    private WarehouseRepository warehouseRepository;

    @Autowired(required = false)
    public void setWarehouseRepository(WarehouseRepository warehouseRepository) {
        this.warehouseRepository = warehouseRepository;
    }

    public TvaVarianceReportService(StockMovementRepository movementRepository,
                                    ItemRepository itemRepository,
                                    StockBalanceRepository stockBalanceRepository,
                                    BusinessContextAccessor context,
                                    BranchScopeGuard branchScopeGuard) {
        this.movementRepository = movementRepository;
        this.itemRepository = itemRepository;
        this.stockBalanceRepository = stockBalanceRepository;
        this.context = context;
        this.branchScopeGuard = branchScopeGuard;
    }

    public TvaVarianceReportResponse generate(Long branchId, Long warehouseId, Long fiscalYearId,
                                            Instant fromDate, Instant toDate, Long categoryId, boolean onlyWithVariance) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long resolvedBranchId = branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(branchId, true)
                : branchId;
        if (warehouseId != null && warehouseRepository != null) {
            Warehouse warehouse = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, warehouseId)
                    .orElseThrow(() -> new WarehouseNotFoundException("Warehouse not found with ID: " + warehouseId));
            if (resolvedBranchId != null && (warehouse.getBranchId() == null || !resolvedBranchId.equals(warehouse.getBranchId()))) {
                throw new UnauthorizedBranchAccessException(
                        "Warehouse " + warehouseId + " does not belong to branch " + resolvedBranchId);
            }
        }

        List<StockMovement> movements = movementRepository
                .findByTenantIdAndCompanyIdAndBranchIdAndFiscalYearId(tenantId, companyId, resolvedBranchId, fiscalYearId);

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
            Item item = itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, itemId).orElse(null);
            if (item == null || (categoryId != null
                    && (item.getCategory() == null || !categoryId.equals(item.getCategory().getId())))) {
                continue;
            }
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
            BigDecimal unitCost = resolveUnitCost(tenantId, companyId, item, warehouseId, ms);
            BigDecimal theoreticalCost = theoreticalUsage.multiply(unitCost);
            BigDecimal actualCost = actualUsage.multiply(unitCost);
            BigDecimal recordedWastageCost = recordedWastage.multiply(unitCost);
            BigDecimal unexplainedCost = unexplained.multiply(unitCost);
            BigDecimal totalVarianceCost = totalVariance.multiply(unitCost);
            BigDecimal variancePercent = theoreticalUsage.compareTo(BigDecimal.ZERO) == 0
                    ? BigDecimal.ZERO
                    : totalVariance.divide(theoreticalUsage, 4, java.math.RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100));

            lines.add(new TvaVarianceReportResponse.TvaVarianceLineDto(
                    itemId, item.getSku(), item.getNameEn(),
                    item.getCategory() != null && item.getCategory().getName() != null
                            ? item.getCategory().getName() : "Uncategorized",
                    item.getUom() != null ? item.getUom().getCode() : null,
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

        return new TvaVarianceReportResponse(resolvedBranchId, null, warehouseId, fiscalYearId,
                fromDate, toDate, "NPR", totalTheoreticalCost, totalActualCost,
                totalWastageCost, totalUnexplainedCost, overallVariancePercent, lines);
    }

    private BigDecimal resolveUnitCost(Long tenantId, Long companyId, Item item, Long warehouseId,
                                       List<StockMovement> movements) {
        BigDecimal weightedCost = BigDecimal.ZERO;
        BigDecimal weightedQuantity = BigDecimal.ZERO;
        if (item.getUom() != null) {
            List<StockBalance> balances = stockBalanceRepository.findByTenantIdAndCompanyIdAndItemIdAndUnitId(
                    tenantId, companyId, item.getId(), item.getUom().getId());
            for (StockBalance balance : balances) {
                if (warehouseId != null && !warehouseId.equals(balance.getWarehouseId())) continue;
                BigDecimal quantity = balance.getOnHandQty() != null && balance.getOnHandQty().signum() > 0
                        ? balance.getOnHandQty() : BigDecimal.ZERO;
                BigDecimal cost = balance.getUnitCost();
                if (cost != null && cost.signum() > 0 && quantity.signum() > 0) {
                    weightedCost = weightedCost.add(cost.multiply(quantity));
                    weightedQuantity = weightedQuantity.add(quantity);
                }
            }
        }
        if (weightedQuantity.signum() > 0) {
            return weightedCost.divide(weightedQuantity, 4, java.math.RoundingMode.HALF_UP);
        }

        BigDecimal latestReceiptCost = movements.stream()
                .filter(m -> "GOODS_RECEIPT".equals(m.getReferenceType()))
                .filter(m -> m.getUnitCost() != null && m.getUnitCost().signum() > 0)
                .max(Comparator.comparing(StockMovement::getMovementDate))
                .map(StockMovement::getUnitCost)
                .orElse(null);
        if (latestReceiptCost != null) return latestReceiptCost;
        return item.getPurchasePrice() != null && item.getPurchasePrice().signum() > 0
                ? item.getPurchasePrice() : BigDecimal.ZERO;
    }
}
