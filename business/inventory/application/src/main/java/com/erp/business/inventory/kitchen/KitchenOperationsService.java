package com.erp.business.inventory.kitchen;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.recipe.RecipePort;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.uom.UomConversionPort;
import com.erp.business.inventory.kitchen.dto.*;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class KitchenOperationsService {

    private final BusinessContextAccessor context;
    private final BranchScopeGuard branchScopeGuard;
    private final StockMovementService stockMovementService;
    private final ItemService itemService;
    private final UomConversionPort uomConversionPort;
    private final RecipePort recipePort;

    public KitchenOperationsService(BusinessContextAccessor context,
                                    BranchScopeGuard branchScopeGuard,
                                    StockMovementService stockMovementService,
                                    ItemService itemService,
                                    UomConversionPort uomConversionPort,
                                    RecipePort recipePort) {
        this.context = context;
        this.branchScopeGuard = branchScopeGuard;
        this.stockMovementService = stockMovementService;
        this.itemService = itemService;
        this.uomConversionPort = uomConversionPort;
        this.recipePort = recipePort;
    }

    @Transactional
    public KitchenOperationResponse recordWastage(WastageRequest req) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        if (branchScopeGuard != null && req.branchId() != null) {
            branchScopeGuard.verifyBranchOwnership(tenantId, companyId, req.branchId());
        }

        List<StockMovementLineRequest> lines = new ArrayList<>();
        for (WastageLineRequest line : req.lines()) {
            ItemService.ItemResponse item = itemService.findById(line.itemId()).orElse(null);
            Long baseUnitId = item != null ? item.getUnitId() : line.unitId();
            BigDecimal qty = line.quantity();
            if (line.unitId() != null && baseUnitId != null && !line.unitId().equals(baseUnitId)) {
                qty = uomConversionPort.convert(tenantId, companyId, line.itemId(), line.unitId(), baseUnitId, qty);
            }
            String unitCode = item != null ? item.getUnitCode() : null;
            lines.add(new StockMovementLineRequest(req.warehouseId(), line.itemId(), unitCode, qty));
        }

        long referenceId = System.currentTimeMillis();
        String referenceNumber = "WST-" + referenceId;
        StockReceiptRequest stockReq = new StockReceiptRequest(
                "KITCHEN_WASTAGE", referenceId, referenceNumber, req.wastageDate() != null ? req.wastageDate() : java.time.Instant.now(),
                "system", req.notes(), lines, req.branchId(), req.fiscalYearId());
        stockMovementService.postIssue(stockReq);
        return new KitchenOperationResponse(referenceId, referenceNumber, lines.size());
    }

    @Transactional
    public KitchenOperationResponse recordBatchPrep(BatchPrepRequest req) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        if (branchScopeGuard != null && req.branchId() != null) {
            branchScopeGuard.verifyBranchOwnership(tenantId, companyId, req.branchId());
        }

        ItemService.ItemResponse finished = itemService.findById(req.finishedItemId()).orElse(null);
        Long baseUnitId = finished != null ? finished.getUnitId() : req.unitId();
        BigDecimal producedQty = req.producedQty();
        if (req.unitId() != null && baseUnitId != null && !req.unitId().equals(baseUnitId)) {
            producedQty = uomConversionPort.convert(tenantId, companyId, req.finishedItemId(), req.unitId(), baseUnitId, producedQty);
        }

        var exploded = recipePort.explodeForSale(tenantId, companyId, req.finishedItemId(), producedQty);

        long referenceId = System.currentTimeMillis();
        String referenceNumber = "PREP-" + referenceId;

        List<StockMovementLineRequest> consumeLines = new ArrayList<>();
        for (var ing : exploded) {
            consumeLines.add(new StockMovementLineRequest(req.warehouseId(), ing.ingredientItemId(), ing.baseUnitCode(), ing.quantity()));
        }
        if (!consumeLines.isEmpty()) {
            StockReceiptRequest consumeReq = new StockReceiptRequest(
                    "BATCH_PREP_CONSUME", referenceId, referenceNumber, req.prepDate() != null ? req.prepDate() : java.time.Instant.now(),
                    "system", req.notes(), consumeLines, req.branchId(), req.fiscalYearId());
            stockMovementService.postIssue(consumeReq);
        }

        List<StockMovementLineRequest> produceLines = new ArrayList<>();
        produceLines.add(new StockMovementLineRequest(req.warehouseId(), req.finishedItemId(),
                finished != null ? finished.getUnitCode() : null, producedQty));
        StockReceiptRequest produceReq = new StockReceiptRequest(
                "BATCH_PREP_PRODUCE", referenceId, referenceNumber, req.prepDate() != null ? req.prepDate() : java.time.Instant.now(),
                "system", req.notes(), produceLines, req.branchId(), req.fiscalYearId());
        stockMovementService.postReceipt(produceReq);

        return new KitchenOperationResponse(referenceId, referenceNumber, consumeLines.size() + 1);
    }
}