package com.erp.business.inventory.kitchen;

import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.recipe.RecipePort;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.uom.UomConversionPort;
import com.erp.business.inventory.kitchen.dto.*;
import com.erp.business.inventory.warehouse.exception.WarehouseNotFoundException;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import org.springframework.beans.factory.annotation.Autowired;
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
    private WarehouseRepository warehouseRepository;
    private CompanyFiscalYearRepository fiscalYearRepository;

    @Autowired(required = false)
    public void setWarehouseRepository(WarehouseRepository warehouseRepository) {
        this.warehouseRepository = warehouseRepository;
    }

    @Autowired(required = false)
    public void setFiscalYearRepository(CompanyFiscalYearRepository fiscalYearRepository) {
        this.fiscalYearRepository = fiscalYearRepository;
    }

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
        Long resolvedBranchId = branchScopeGuard != null
                ? branchScopeGuard.resolveWritableBranch(req.branchId())
                : req.branchId();
        validateBranchWarehouse(tenantId, companyId, req.warehouseId(), resolvedBranchId);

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

        java.time.Instant wastageInstant = req.wastageDate() != null ? req.wastageDate() : java.time.Instant.now();
        Long resolvedFiscalYearId = resolveAndValidateFiscalYearId(tenantId, companyId, req.fiscalYearId(), wastageInstant);
        long referenceId = System.currentTimeMillis();
        String referenceNumber = "WST-" + referenceId;
        StockReceiptRequest stockReq = new StockReceiptRequest(
                "KITCHEN_WASTAGE", referenceId, referenceNumber, wastageInstant,
                "system", req.notes(), lines, resolvedBranchId, resolvedFiscalYearId);
        stockMovementService.postIssue(stockReq);
        return new KitchenOperationResponse(referenceId, referenceNumber, lines.size());
    }

    @Transactional
    public KitchenOperationResponse recordBatchPrep(BatchPrepRequest req) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long resolvedBranchId = branchScopeGuard != null
                ? branchScopeGuard.resolveWritableBranch(req.branchId())
                : req.branchId();
        validateBranchWarehouse(tenantId, companyId, req.warehouseId(), resolvedBranchId);

        ItemService.ItemResponse finished = itemService.findById(req.finishedItemId()).orElse(null);
        Long baseUnitId = finished != null ? finished.getUnitId() : req.unitId();
        BigDecimal producedQty = req.producedQty();
        if (req.unitId() != null && baseUnitId != null && !req.unitId().equals(baseUnitId)) {
            producedQty = uomConversionPort.convert(tenantId, companyId, req.finishedItemId(), req.unitId(), baseUnitId, producedQty);
        }

        var exploded = recipePort.explodeForSale(tenantId, companyId, req.finishedItemId(), producedQty);

        java.time.Instant prepInstant = req.prepDate() != null ? req.prepDate() : java.time.Instant.now();
        Long resolvedFiscalYearId = resolveAndValidateFiscalYearId(tenantId, companyId, req.fiscalYearId(), prepInstant);
        long referenceId = System.currentTimeMillis();
        String referenceNumber = "PREP-" + referenceId;

        List<StockMovementLineRequest> consumeLines = new ArrayList<>();
        for (var ing : exploded) {
            consumeLines.add(new StockMovementLineRequest(req.warehouseId(), ing.ingredientItemId(), ing.baseUnitCode(), ing.quantity()));
        }
        if (!consumeLines.isEmpty()) {
            StockReceiptRequest consumeReq = new StockReceiptRequest(
                    "BATCH_PREP_CONSUME", referenceId, referenceNumber, prepInstant,
                    "system", req.notes(), consumeLines, resolvedBranchId, resolvedFiscalYearId);
            stockMovementService.postIssue(consumeReq);
        }

        List<StockMovementLineRequest> produceLines = new ArrayList<>();
        produceLines.add(new StockMovementLineRequest(req.warehouseId(), req.finishedItemId(),
                finished != null ? finished.getUnitCode() : null, producedQty));
        StockReceiptRequest produceReq = new StockReceiptRequest(
                "BATCH_PREP_PRODUCE", referenceId, referenceNumber, prepInstant,
                "system", req.notes(), produceLines, resolvedBranchId, resolvedFiscalYearId);
        stockMovementService.postReceipt(produceReq);

        return new KitchenOperationResponse(referenceId, referenceNumber, consumeLines.size() + 1);
    }

    private Long resolveAndValidateFiscalYearId(Long tenantId, Long companyId, Long requestedFiscalYearId, java.time.Instant txInstant) {
        java.time.LocalDate txDate = txInstant != null
                ? txInstant.atZone(java.time.ZoneId.of("Asia/Kathmandu")).toLocalDate()
                : java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu"));
        Long resolvedFiscalYearId;
        if (requestedFiscalYearId != null) {
            if (requestedFiscalYearId <= 0) {
                throw FiscalYearOperationException.invalidId(String.valueOf(requestedFiscalYearId));
            }
            if (fiscalYearRepository != null
                    && fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, requestedFiscalYearId).isEmpty()) {
                throw FiscalYearOperationException.unauthorizedAccess(
                        "Fiscal year " + requestedFiscalYearId + " does not belong to company " + companyId + ".");
            }
            resolvedFiscalYearId = requestedFiscalYearId;
        } else {
            resolvedFiscalYearId = context != null ? context.findFiscalYearId() : null;
        }
        if (resolvedFiscalYearId != null && resolvedFiscalYearId > 0 && context != null) {
            context.assertFiscalYearWritable(resolvedFiscalYearId, txDate);
        }
        return resolvedFiscalYearId;
    }

    private void validateBranchWarehouse(Long tenantId, Long companyId, Long warehouseId, Long branchId) {
        if (warehouseId == null || warehouseRepository == null) {
            return;
        }
        Warehouse warehouse = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, warehouseId)
                .orElseThrow(() -> new WarehouseNotFoundException("Warehouse not found with ID: " + warehouseId));
        if (branchId != null && (warehouse.getBranchId() == null || !branchId.equals(warehouse.getBranchId()))) {
            throw new UnauthorizedBranchAccessException(
                    "Warehouse " + warehouseId + " does not belong to branch " + branchId);
        }
    }
}