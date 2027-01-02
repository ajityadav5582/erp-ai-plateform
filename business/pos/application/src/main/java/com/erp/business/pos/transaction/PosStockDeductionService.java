package com.erp.business.pos.transaction;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.recipe.ExplodedIngredientDto;
import com.erp.business.inventory.interfaces.recipe.RecipePort;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.inventory.interfaces.unit.UnitService;
import com.erp.business.pos.domain.PosRecipeConsumption;
import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.domain.PosTransactionLine;
import com.erp.business.pos.transaction.infrastructure.persistence.PosRecipeConsumptionRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Coordinates POS inventory deductions and reversals for both standard stockable goods
 * ({@code POS_TRANSACTION}) and kitchen/manufactured recipe dishes ({@code POS_RECIPE}
 * / {@code POS_RECIPE_RETURN}), preserving branch and fiscal-year scoping and idempotency.
 */
@Slf4j
@Service
@Transactional
public class PosStockDeductionService {

    public static final String REF_POS_TRANSACTION = "POS_TRANSACTION";
    public static final String REF_POS_RECIPE = "POS_RECIPE";
    public static final String REF_POS_RETURN = "POS_RETURN";
    public static final String REF_POS_RECIPE_RETURN = "POS_RECIPE_RETURN";

    private static final int QTY_SCALE = 6;

    private final ItemService itemService;
    private final RecipePort recipePort;
    private final StockMovementService stockMovementService;
    private final PosRecipeConsumptionRepository consumptionRepository;
    private final UnitService unitService;
    private final BusinessContextAccessor context;
    private com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService batchSerialTrackingService;

    @Autowired(required = false)
    public void setBatchSerialTrackingService(
            com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService batchSerialTrackingService) {
        this.batchSerialTrackingService = batchSerialTrackingService;
    }

    @Autowired
    public PosStockDeductionService(
            ItemService itemService,
            @Autowired(required = false) RecipePort recipePort,
            StockMovementService stockMovementService,
            PosRecipeConsumptionRepository consumptionRepository,
            @Autowired(required = false) UnitService unitService,
            @Autowired(required = false) BusinessContextAccessor context) {
        this.itemService = itemService;
        this.recipePort = recipePort;
        this.stockMovementService = stockMovementService;
        this.consumptionRepository = consumptionRepository;
        this.unitService = unitService;
        this.context = context;
    }

    public PosStockDeductionService(
            ItemService itemService,
            RecipePort recipePort,
            StockMovementService stockMovementService,
            PosRecipeConsumptionRepository consumptionRepository,
            BusinessContextAccessor context) {
        this(itemService, recipePort, stockMovementService, consumptionRepository, null, context);
    }

    /**
     * Deducts stock on checkout: standard inventory items are issued under {@code POS_TRANSACTION};
     * manufactured items with recipes are exploded via {@link RecipePort}, snapshotted in
     * {@code pos_recipe_consumptions}, aggregated per {@code (warehouseId, ingredientItemId, unitId)},
     * and issued under {@code POS_RECIPE}.
     */
    public DeductionOutcome deductForCheckout(PosTransaction tx,
                                              List<PosTransactionLine> lines,
                                              Map<Long, ItemService.ItemResponse> itemCache) {
        return deductForCheckout(tx, tx != null ? tx.getTransactionNumber() : null, lines, itemCache);
    }

    public DeductionOutcome deductForCheckout(PosTransaction tx,
                                              String transactionNumber,
                                              List<PosTransactionLine> lines,
                                              Map<Long, ItemService.ItemResponse> itemCache) {
        if (tx == null || lines == null || lines.isEmpty() || tx.getWarehouseId() == null) {
            return DeductionOutcome.empty();
        }
        String referenceNumber = (transactionNumber != null && !transactionNumber.isBlank())
                ? transactionNumber
                : tx.getTransactionNumber();

        Long tenantId = tx.getTenantId();
        Long companyId = tx.getCompanyId();
        Long branchId = tx.getBranchId();
        Long warehouseId = tx.getWarehouseId();
        Long fiscalYearId = resolveVerifiedFiscalYearId(tx, true);
        String actor = context != null && context.getUserId() != null ? context.getUserId() : tx.getCashierId();
        Instant when = Instant.now();

        List<StockMovementLineRequest> standardLines = new ArrayList<>();
        Map<IngredientKey, AggregatedIngredientLine> aggregatedIngredients = new LinkedHashMap<>();
        List<PosRecipeConsumption> newConsumptions = new ArrayList<>();

        for (PosTransactionLine line : lines) {
            if (line.getItemId() == null || line.getQuantity() == null || line.getQuantity().signum() <= 0) {
                continue;
            }
            ItemService.ItemResponse item = resolveItem(line.getItemId(), itemCache);
            if (item == null || "SERVICE".equalsIgnoreCase(item.getItemType())) {
                continue;
            }

            if (Boolean.TRUE.equals(item.getIsManufactured())) {
                if (recipePort == null) {
                    log.debug("RecipePort unavailable; skipping recipe explosion for manufactured item {}", line.getItemId());
                    continue;
                }
                List<ExplodedIngredientDto> exploded = recipePort.explodeForSale(
                        tenantId, companyId, line.getItemId(), line.getQuantity());
                if (exploded.isEmpty()) {
                    continue;
                }
                if (branchId == null) {
                    throw new IllegalStateException("Branch ID is required to record recipe consumption for POS transaction " + tx.getId());
                }
                if (fiscalYearId == null || fiscalYearId <= 0) {
                    throw FiscalYearOperationException.missingContext();
                }

                Long txLineId = line.getId() != null ? line.getId() : (long) line.getLineNumber();
                for (ExplodedIngredientDto ing : exploded) {
                    if (ing.quantity() == null || ing.quantity().signum() <= 0) {
                        continue;
                    }
                    // Idempotency guard per (tenantId, companyId, posTransactionLineId, ingredientItemId)
                    boolean alreadySnapshotted = consumptionRepository
                            .findByTenantIdAndCompanyIdAndPosTransactionLineIdAndIngredientItemId(
                                    tenantId, companyId, txLineId, ing.ingredientItemId())
                            .isPresent();
                    if (!alreadySnapshotted) {
                        newConsumptions.add(PosRecipeConsumption.record(
                                tenantId,
                                companyId,
                                branchId,
                                fiscalYearId,
                                warehouseId,
                                tx.getId(),
                                txLineId,
                                line.getItemId(),
                                ing.recipeId(),
                                ing.ingredientItemId(),
                                ing.quantity(),
                                ing.baseUnitId()
                        ));
                    }

                    IngredientKey key = new IngredientKey(warehouseId, ing.ingredientItemId(), ing.baseUnitId());
                    aggregatedIngredients.compute(key, (k, existing) -> {
                        if (existing == null) {
                            return new AggregatedIngredientLine(warehouseId, ing.ingredientItemId(), ing.baseUnitCode(), ing.quantity());
                        }
                        existing.quantity = existing.quantity.add(ing.quantity());
                        return existing;
                    });
                }
            } else if (isStandardIssueRequired(item)) {
                BigDecimal freeQty = line.getFreeQty() != null ? line.getFreeQty() : BigDecimal.ZERO;
                BigDecimal physicalQty = line.totalPhysicalQuantity();
                boolean batchOrExpiryTracked = Boolean.TRUE.equals(item.getIsBatchTracked())
                        || Boolean.TRUE.equals(item.getIsExpiryTracked());
                if (batchSerialTrackingService != null && batchOrExpiryTracked) {
                    com.erp.business.inventory.interfaces.batch.OutboundLotAllocation alloc =
                            batchSerialTrackingService.allocateOutbound(
                                    new com.erp.business.inventory.interfaces.batch.OutboundLotRequest(
                                            tenantId, companyId, branchId, line.getItemId(),
                                            physicalQty, line.getBatchNumber(), null,
                                            tx.getTransactionDate(), null, warehouseId));
                    if (alloc != null && (alloc.batchNumber() != null || alloc.expiryDate() != null)) {
                        line.assignFreeAndBatch(freeQty, alloc.batchNumber(), alloc.expiryDate());
                    }
                }
                standardLines.add(new StockMovementLineRequest(
                        warehouseId, line.getItemId(), line.getUomCode(), physicalQty,
                        null, line.getBatchNumber(), line.getExpiryDate(), freeQty, null));
            }
        }

        if (!newConsumptions.isEmpty()) {
            consumptionRepository.saveAll(newConsumptions);
        }

        StockReceiptRequest standardReq = null;
        BigDecimal recipeCogsCost = BigDecimal.ZERO;
        if (!standardLines.isEmpty()) {
            standardReq = new StockReceiptRequest(
                    REF_POS_TRANSACTION, tx.getId(), referenceNumber,
                    when, actor, null, standardLines, branchId, fiscalYearId);
            stockMovementService.postIssue(standardReq);
        }

        StockReceiptRequest recipeReq = null;
        if (!aggregatedIngredients.isEmpty()) {
            List<StockMovementLineRequest> recipeLines = aggregatedIngredients.values().stream()
                    .map(agg -> new StockMovementLineRequest(
                            agg.warehouseId, agg.ingredientItemId, agg.unitCode,
                            agg.quantity.setScale(QTY_SCALE, RoundingMode.HALF_UP)))
                    .toList();
            recipeReq = new StockReceiptRequest(
                    REF_POS_RECIPE, tx.getId(), referenceNumber,
                    when, actor, "Recipe BOM deduction for " + referenceNumber,
                    recipeLines, branchId, fiscalYearId);
            var recipeIssue = stockMovementService.postIssue(recipeReq);
            recipeCogsCost = recipeIssue != null && recipeIssue.totalCost() != null
                    ? recipeIssue.totalCost() : BigDecimal.ZERO;
        }

        return new DeductionOutcome(standardReq, recipeReq, recipeCogsCost);
    }

    /**
     * Used in {@code TransactionCallbacks.onRollback} when checkout aborts after
     * stock movements were posted across a service/HTTP boundary.
     */
    public void reverseOnRollback(DeductionOutcome outcome) {
        if (outcome == null) {
            return;
        }
        if (outcome.standardRequest() != null) {
            stockMovementService.reverseIssue(outcome.standardRequest());
        }
        if (outcome.recipeRequest() != null) {
            stockMovementService.reverseIssue(outcome.recipeRequest());
        }
    }

    /**
     * Reverses all standard tracked stock issues AND unreversed recipe ingredient consumptions
     * when a completed POS transaction is voided.
     */
    public void reverseForVoid(PosTransaction tx) {
        if (tx == null || tx.getWarehouseId() == null) {
            return;
        }
        Long tenantId = tx.getTenantId();
        Long companyId = tx.getCompanyId();
        Long fiscalYearId = resolveVerifiedFiscalYearId(tx, true);
        String actor = context != null && context.getUserId() != null ? context.getUserId() : tx.getCashierId();
        Instant when = Instant.now();

        List<StockMovementLineRequest> standardLines = buildStandardLines(tx.getWarehouseId(), tx.getLines());
        if (!standardLines.isEmpty()) {
            StockReceiptRequest voidStandardReq = new StockReceiptRequest(
                    REF_POS_TRANSACTION, tx.getId(), tx.getTransactionNumber(),
                    when, actor, "POS void reversal " + tx.getTransactionNumber(),
                    standardLines, tx.getBranchId(), fiscalYearId);
            stockMovementService.reverseIssue(voidStandardReq);
        }

        List<PosRecipeConsumption> unreversed = consumptionRepository
                .findUnreversedByTransaction(tenantId, companyId, tx.getId());
        if (unreversed.isEmpty()) {
            return;
        }

        Map<IngredientKey, AggregatedIngredientLine> aggregated = new LinkedHashMap<>();
        for (PosRecipeConsumption c : unreversed) {
            BigDecimal remaining = c.getRemainingReversibleQty();
            if (remaining.signum() <= 0) {
                continue;
            }
            String unitCode = resolveUnitCode(c.getUnitId(), c.getIngredientItemId());
            IngredientKey key = new IngredientKey(c.getWarehouseId(), c.getIngredientItemId(), c.getUnitId());
            aggregated.compute(key, (k, existing) -> {
                if (existing == null) {
                    return new AggregatedIngredientLine(c.getWarehouseId(), c.getIngredientItemId(), unitCode, remaining);
                }
                existing.quantity = existing.quantity.add(remaining);
                return existing;
            });
            c.markFullyReversed();
        }

        if (!aggregated.isEmpty()) {
            List<StockMovementLineRequest> recipeLines = aggregated.values().stream()
                    .map(agg -> new StockMovementLineRequest(
                            agg.warehouseId, agg.ingredientItemId, agg.unitCode,
                            agg.quantity.setScale(QTY_SCALE, RoundingMode.HALF_UP)))
                    .toList();
            StockReceiptRequest voidRecipeReq = new StockReceiptRequest(
                    REF_POS_RECIPE, tx.getId(), tx.getTransactionNumber(),
                    when, actor, "POS void recipe reversal " + tx.getTransactionNumber(),
                    recipeLines, tx.getBranchId(), fiscalYearId);
            stockMovementService.reverseIssue(voidRecipeReq);
            consumptionRepository.saveAll(unreversed);
        }
    }

    /**
     * Restocks standard returned goods under {@code POS_RETURN} and proportionally restores
     * recipe ingredients under {@code POS_RECIPE_RETURN} from {@code pos_recipe_consumptions}.
     */
    public void reverseForReturn(PosTransaction creditNote,
                                 PosTransaction originalTx,
                                 List<PosTransactionLine> returnLines) {
        if (creditNote == null || originalTx == null || originalTx.getWarehouseId() == null) {
            return;
        }
        List<PosTransactionLine> effectiveReturnLines = returnLines != null && !returnLines.isEmpty()
                ? returnLines
                : originalTx.getLines();
        if (effectiveReturnLines == null || effectiveReturnLines.isEmpty()) {
            return;
        }

        Long tenantId = originalTx.getTenantId();
        Long companyId = originalTx.getCompanyId();
        Long fiscalYearId = creditNote.getFiscalYearId() != null
                ? creditNote.getFiscalYearId()
                : resolveVerifiedFiscalYearId(originalTx, false);
        String actor = originalTx.getCashierId() != null ? originalTx.getCashierId() : "system";
        Instant when = Instant.now();

        List<StockMovementLineRequest> standardReturnLines = new ArrayList<>();
        Map<IngredientKey, AggregatedIngredientLine> aggregatedRecipeRestock = new LinkedHashMap<>();
        List<PosRecipeConsumption> modifiedConsumptions = new ArrayList<>();

        List<PosTransactionLine> originalLines = originalTx.getLines() != null ? originalTx.getLines() : List.of();
        for (int idx = 0; idx < effectiveReturnLines.size(); idx++) {
            PosTransactionLine retLine = effectiveReturnLines.get(idx);
            if (retLine.getItemId() == null || retLine.getQuantity() == null || retLine.getQuantity().abs().signum() <= 0) {
                continue;
            }
            ItemService.ItemResponse item = itemService.findById(retLine.getItemId()).orElse(null);

            if (item != null && Boolean.TRUE.equals(item.getIsManufactured())) {
                PosTransactionLine matchedOriginal = matchOriginalLine(originalLines, retLine, idx);
                if (matchedOriginal == null || matchedOriginal.getQuantity() == null || matchedOriginal.getQuantity().signum() <= 0) {
                    continue;
                }
                Long origLineId = matchedOriginal.getId() != null ? matchedOriginal.getId() : (long) matchedOriginal.getLineNumber();
                List<PosRecipeConsumption> lineConsumptions = consumptionRepository
                        .findUnreversedByTransactionLine(tenantId, companyId, origLineId);
                if (lineConsumptions.isEmpty()) {
                    continue;
                }

                BigDecimal ratio = retLine.getQuantity().abs()
                        .divide(matchedOriginal.getQuantity(), 12, RoundingMode.HALF_UP)
                        .min(BigDecimal.ONE);

                for (PosRecipeConsumption c : lineConsumptions) {
                    BigDecimal proportionalQty = c.getDeductedQty().multiply(ratio).setScale(QTY_SCALE, RoundingMode.HALF_UP);
                    BigDecimal remaining = c.getRemainingReversibleQty();
                    BigDecimal restoreQty = proportionalQty.min(remaining);
                    if (restoreQty.signum() <= 0) {
                        continue;
                    }
                    String unitCode = resolveUnitCode(c.getUnitId(), c.getIngredientItemId());
                    IngredientKey key = new IngredientKey(c.getWarehouseId(), c.getIngredientItemId(), c.getUnitId());
                    aggregatedRecipeRestock.compute(key, (k, existing) -> {
                        if (existing == null) {
                            return new AggregatedIngredientLine(c.getWarehouseId(), c.getIngredientItemId(), unitCode, restoreQty);
                        }
                        existing.quantity = existing.quantity.add(restoreQty);
                        return existing;
                    });
                    c.addReversedQty(restoreQty);
                    modifiedConsumptions.add(c);
                }
            } else if (item == null || isStandardIssueRequired(item)) {
                BigDecimal freeQty = retLine.getFreeQty() != null ? retLine.getFreeQty() : BigDecimal.ZERO;
                standardReturnLines.add(new StockMovementLineRequest(
                        originalTx.getWarehouseId(),
                        retLine.getItemId(),
                        retLine.getUomCode(),
                        retLine.totalPhysicalQuantity().abs(),
                        null,
                        retLine.getBatchNumber(),
                        retLine.getExpiryDate(),
                        freeQty,
                        null));
            }
        }

        if (!standardReturnLines.isEmpty()) {
            StockReceiptRequest returnStdReq = new StockReceiptRequest(
                    REF_POS_RETURN,
                    creditNote.getId(),
                    creditNote.getTransactionNumber(),
                    when,
                    actor,
                    "POS Bill Return restock: " + creditNote.getVoidReason(),
                    standardReturnLines,
                    originalTx.getBranchId(),
                    fiscalYearId
            );
            stockMovementService.postReceipt(returnStdReq);
        }

        if (!aggregatedRecipeRestock.isEmpty()) {
            List<StockMovementLineRequest> recipeRestockLines = aggregatedRecipeRestock.values().stream()
                    .map(agg -> new StockMovementLineRequest(
                            agg.warehouseId, agg.ingredientItemId, agg.unitCode,
                            agg.quantity.setScale(QTY_SCALE, RoundingMode.HALF_UP)))
                    .toList();
            StockReceiptRequest returnRecipeReq = new StockReceiptRequest(
                    REF_POS_RECIPE_RETURN,
                    creditNote.getId(),
                    creditNote.getTransactionNumber(),
                    when,
                    actor,
                    "POS Recipe Return restock: " + creditNote.getTransactionNumber(),
                    recipeRestockLines,
                    originalTx.getBranchId(),
                    fiscalYearId
            );
            stockMovementService.postReceipt(returnRecipeReq);
            consumptionRepository.saveAll(modifiedConsumptions);
        }
    }

    private PosTransactionLine matchOriginalLine(List<PosTransactionLine> originalLines,
                                                 PosTransactionLine retLine,
                                                 int index) {
        if (retLine.getId() != null) {
            for (PosTransactionLine orig : originalLines) {
                if (orig.getId() != null && orig.getId().equals(retLine.getId())) {
                    return orig;
                }
            }
        }
        if (index >= 0 && index < originalLines.size()) {
            PosTransactionLine candidate = originalLines.get(index);
            if (retLine.getItemId().equals(candidate.getItemId())) {
                return candidate;
            }
        }
        return originalLines.stream()
                .filter(o -> retLine.getItemId().equals(o.getItemId()) && o.getLineNumber() == retLine.getLineNumber())
                .findFirst()
                .orElseGet(() -> originalLines.stream()
                        .filter(o -> retLine.getItemId().equals(o.getItemId()))
                        .findFirst()
                        .orElse(null));
    }

    private List<StockMovementLineRequest> buildStandardLines(Long warehouseId, List<PosTransactionLine> lines) {
        List<StockMovementLineRequest> stockLines = new ArrayList<>();
        if (lines == null) {
            return stockLines;
        }
        for (PosTransactionLine line : lines) {
            if (line.getItemId() == null || line.getQuantity() == null || line.getQuantity().signum() <= 0) {
                continue;
            }
            ItemService.ItemResponse item = itemService.findById(line.getItemId()).orElse(null);
            if (isStandardIssueRequired(item) && !Boolean.TRUE.equals(item.getIsManufactured())) {
                BigDecimal freeQty = line.getFreeQty() != null ? line.getFreeQty() : BigDecimal.ZERO;
                stockLines.add(new StockMovementLineRequest(
                        warehouseId, line.getItemId(), line.getUomCode(), line.totalPhysicalQuantity(),
                        null, line.getBatchNumber(), line.getExpiryDate(), freeQty, null));
            }
        }
        return stockLines;
    }

    private boolean isStandardIssueRequired(ItemService.ItemResponse item) {
        if (item == null) {
            return false;
        }
        if (!Boolean.TRUE.equals(item.getIsStockable())) {
            return false;
        }
        if ("SERVICE".equalsIgnoreCase(item.getItemType())) {
            return false;
        }
        if (Boolean.FALSE.equals(item.getIsPurchasable())) {
            return false;
        }
        if ("FINISHED_GOODS".equalsIgnoreCase(item.getItemType())) {
            return false;
        }
        return true;
    }

    private ItemService.ItemResponse resolveItem(Long itemId, Map<Long, ItemService.ItemResponse> itemCache) {
        if (itemCache != null && itemCache.containsKey(itemId)) {
            return itemCache.get(itemId);
        }
        return itemService.findById(itemId).orElse(null);
    }

    private String resolveUnitCode(Long unitId, Long ingredientItemId) {
        if (unitService != null && unitId != null) {
            var unitOpt = unitService.findById(unitId);
            if (unitOpt.isPresent() && unitOpt.get().getCode() != null) {
                return unitOpt.get().getCode();
            }
        }
        if (ingredientItemId != null) {
            return itemService.findById(ingredientItemId)
                    .map(ItemService.ItemResponse::getUnitCode)
                    .orElseThrow(() -> new IllegalStateException("Cannot resolve base unit code for ingredient " + ingredientItemId));
        }
        throw new IllegalStateException("Cannot resolve unit code for unit ID: " + unitId);
    }

    private Long resolveVerifiedFiscalYearId(PosTransaction tx, boolean assertWritable) {
        Long activeFy = context != null ? context.findFiscalYearId() : null;
        Long resolved = (activeFy != null && activeFy > 0) ? activeFy : tx.getFiscalYearId();
        if (assertWritable && context != null && resolved != null && resolved > 0) {
            context.assertFiscalYearWritable(resolved, tx.getTransactionDate());
        }
        return resolved;
    }

    public record DeductionOutcome(StockReceiptRequest standardRequest, StockReceiptRequest recipeRequest, BigDecimal recipeCogsCost) {
        public DeductionOutcome(StockReceiptRequest standardRequest, StockReceiptRequest recipeRequest) {
            this(standardRequest, recipeRequest, BigDecimal.ZERO);
        }
        public static DeductionOutcome empty() {
            return new DeductionOutcome(null, null, BigDecimal.ZERO);
        }
    }

    private record IngredientKey(Long warehouseId, Long ingredientItemId, Long unitId) {
    }

    private static final class AggregatedIngredientLine {
        final Long warehouseId;
        final Long ingredientItemId;
        final String unitCode;
        BigDecimal quantity;

        AggregatedIngredientLine(Long warehouseId, Long ingredientItemId, String unitCode, BigDecimal quantity) {
            this.warehouseId = warehouseId;
            this.ingredientItemId = ingredientItemId;
            this.unitCode = unitCode;
            this.quantity = quantity;
        }
    }
}
