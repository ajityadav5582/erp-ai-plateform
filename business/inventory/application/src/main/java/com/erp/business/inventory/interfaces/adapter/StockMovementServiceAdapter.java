package com.erp.business.inventory.interfaces.adapter;

import com.erp.business.inventory.domain.StockMovement;
import com.erp.business.inventory.interfaces.stock.StockMovementBatchResponse;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.business.inventory.stock.StockMovementBatchResult;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Driving adapter that implements the public stock-movement port by delegating
 * to the internal use-case service, resolving tenant and company from the
 * current request context.
 *
 * <p>This is the in-process wiring of the port. When Inventory is consumed over
 * the wire, the caller supplies its own adapter (an HTTP client) against the
 * very same port - the port is the contract, this class is one implementation.
 */
@Component
public class StockMovementServiceAdapter implements StockMovementService {

    private final com.erp.business.inventory.stock.StockMovementService internalStockMovementService;
    private final BusinessContextAccessor contextAccessor;

    public StockMovementServiceAdapter(
            com.erp.business.inventory.stock.StockMovementService internalStockMovementService,
            BusinessContextAccessor contextAccessor) {
        this.internalStockMovementService = internalStockMovementService;
        this.contextAccessor = contextAccessor;
    }

    @Override
    public StockMovementBatchResponse postReceipt(Long tenantId, Long companyId, StockReceiptRequest request) {
        Long resolvedTenantId = resolveTenantId(tenantId);
        Long resolvedCompanyId = resolveCompanyId(companyId);
        StockMovementBatchResult result =
                internalStockMovementService.postReceiptBatch(resolvedTenantId, resolvedCompanyId, request);
        return toResponse(request, result);
    }

    @Override
    public StockMovementBatchResponse postReceipt(StockReceiptRequest request) {
        return postReceipt(null, null, request);
    }

    @Override
    public StockMovementBatchResponse reverseReceipt(Long tenantId, Long companyId, StockReceiptRequest request) {
        Long resolvedTenantId = resolveTenantId(tenantId);
        Long resolvedCompanyId = resolveCompanyId(companyId);
        StockMovementBatchResult result =
                internalStockMovementService.reverseReceiptBatch(resolvedTenantId, resolvedCompanyId, request);
        return toResponse(request, result);
    }

    @Override
    public StockMovementBatchResponse reverseReceipt(StockReceiptRequest request) {
        return reverseReceipt(null, null, request);
    }

    @Override
    public StockMovementBatchResponse postIssue(Long tenantId, Long companyId, StockReceiptRequest request) {
        Long resolvedTenantId = resolveTenantId(tenantId);
        Long resolvedCompanyId = resolveCompanyId(companyId);
        StockMovementBatchResult result =
                internalStockMovementService.postIssueBatch(resolvedTenantId, resolvedCompanyId, request);
        return toResponse(request, result);
    }

    @Override
    public StockMovementBatchResponse postIssue(StockReceiptRequest request) {
        return postIssue(null, null, request);
    }

    @Override
    public StockMovementBatchResponse reverseIssue(Long tenantId, Long companyId, StockReceiptRequest request) {
        Long resolvedTenantId = resolveTenantId(tenantId);
        Long resolvedCompanyId = resolveCompanyId(companyId);
        StockMovementBatchResult result =
                internalStockMovementService.reverseIssueBatch(resolvedTenantId, resolvedCompanyId, request);
        return toResponse(request, result);
    }

    @Override
    public StockMovementBatchResponse reverseIssue(StockReceiptRequest request) {
        return reverseIssue(null, null, request);
    }

    @Override
    public StockMovementBatchResponse reserve(Long tenantId, Long companyId, StockReceiptRequest request) {
        Long resolvedTenantId = resolveTenantId(tenantId);
        Long resolvedCompanyId = resolveCompanyId(companyId);
        StockMovementBatchResult result =
                internalStockMovementService.reserveBatch(resolvedTenantId, resolvedCompanyId, request);
        return toResponse(request, result);
    }

    @Override
    public StockMovementBatchResponse reserve(StockReceiptRequest request) {
        return reserve(null, null, request);
    }

    @Override
    public StockMovementBatchResponse release(Long tenantId, Long companyId, StockReceiptRequest request) {
        Long resolvedTenantId = resolveTenantId(tenantId);
        Long resolvedCompanyId = resolveCompanyId(companyId);
        StockMovementBatchResult result =
                internalStockMovementService.releaseBatch(resolvedTenantId, resolvedCompanyId, request);
        return toResponse(request, result);
    }

    @Override
    public StockMovementBatchResponse release(StockReceiptRequest request) {
        return release(null, null, request);
    }

    @Override
    public void allocateLandedCostToBalance(Long tenantId, Long companyId,
                                            Long warehouseId, Long itemId, String uomCode,
                                            java.math.BigDecimal receivedQuantity,
                                            java.math.BigDecimal deltaExtraCost) {
        Long resolvedTenantId = resolveTenantId(tenantId);
        Long resolvedCompanyId = resolveCompanyId(companyId);
        internalStockMovementService.allocateLandedCostToBalance(
                resolvedTenantId, resolvedCompanyId, warehouseId, itemId, uomCode,
                receivedQuantity, deltaExtraCost);
    }

    private Long resolveTenantId(Long explicitTenantId) {
        if (explicitTenantId != null) {
            return explicitTenantId;
        }
        String ctxTenant = com.erp.platform.common.tenancy.TenantContext.getTenantId();
        if (ctxTenant != null && !ctxTenant.isBlank()) {
            return Long.parseLong(ctxTenant);
        }
        return contextAccessor.getTenantId();
    }

    private Long resolveCompanyId(Long explicitCompanyId) {
        if (explicitCompanyId != null) {
            return explicitCompanyId;
        }
        Long ctxCompany = contextAccessor.findCompanyId();
        if (ctxCompany != null) {
            return ctxCompany;
        }
        return contextAccessor.getCompanyId();
    }

    private StockMovementBatchResponse toResponse(StockReceiptRequest request, StockMovementBatchResult result) {
        List<Long> ids = result.movements().stream().map(StockMovement::getId).toList();
        java.math.BigDecimal totalCost = result.movements().stream()
                .map(m -> (m.getQuantity() != null ? m.getQuantity().abs() : java.math.BigDecimal.ZERO)
                        .multiply(m.getUnitCost() != null ? m.getUnitCost() : java.math.BigDecimal.ZERO))
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        return new StockMovementBatchResponse(
                request.referenceType(),
                request.referenceId(),
                result.postedCount(),
                result.alreadyExisted(),
                ids,
                totalCost);
    }
}
