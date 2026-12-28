package com.erp.business.inventory.interfaces.rest;

import com.erp.business.inventory.batch.BatchSerialTrackingServiceImpl;
import com.erp.business.inventory.batch.dto.BatchTraceResponse;
import com.erp.business.inventory.batch.dto.ExpiryReportResponse;
import com.erp.business.inventory.batch.dto.ItemBatchResponse;
import com.erp.business.inventory.batch.dto.ItemSerialResponse;
import com.erp.business.inventory.domain.ItemSerialStatus;
import com.erp.business.inventory.shared.security.InventoryPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for opt-in Batch/Expiry (FEFO), Expiry Report, Batch Recall Trace,
 * and Serial Numbers lookup.
 */
@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
@RequiresModule({"INVENTORY", "POS", "PROCUREMENT", "SALES"})
public class BatchAndSerialController {

    private final BatchSerialTrackingServiceImpl trackingService;
    private final BusinessContextAccessor context;

    @GetMapping("/batches")
    @RequiresPermission(value = {
            InventoryPermissions.INVENTORY_VIEW,
            "REPORT_VIEW"
    }, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<List<ItemBatchResponse>> listBatches(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) Long itemId,
            @RequestParam(defaultValue = "false") boolean includeZero) {
        Long effectiveBranchId = branchId != null ? branchId : BranchReadScope.resolveReadBranchId();
        return ResponseEntity.ok(trackingService.listBatches(
                context.getTenantId(), context.getCompanyId(), effectiveBranchId, itemId, includeZero));
    }

    @GetMapping("/batches/expiry-report")
    @RequiresPermission(value = {
            InventoryPermissions.INVENTORY_VIEW,
            "REPORT_VIEW"
    }, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<ExpiryReportResponse> getExpiryReport(
            @RequestParam(defaultValue = "90") int days,
            @RequestParam(required = false) Long branchId) {
        Long effectiveBranchId = branchId != null ? branchId : BranchReadScope.resolveReadBranchId();
        return ResponseEntity.ok(trackingService.getExpiryReport(
                context.getTenantId(), context.getCompanyId(), effectiveBranchId, days));
    }

    @GetMapping("/batches/trace")
    @RequiresPermission(value = {
            InventoryPermissions.INVENTORY_VIEW,
            "REPORT_VIEW"
    }, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<BatchTraceResponse> getBatchTrace(
            @RequestParam Long itemId,
            @RequestParam String batchNumber) {
        return ResponseEntity.ok(trackingService.getBatchTrace(
                context.getTenantId(), context.getCompanyId(), itemId, batchNumber));
    }

    @GetMapping("/serials")
    @RequiresPermission(value = {
            InventoryPermissions.INVENTORY_VIEW,
            "REPORT_VIEW",
            "SALES_INVOICE_CREATE"
    }, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<List<ItemSerialResponse>> listSerials(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) Long itemId,
            @RequestParam(required = false) ItemSerialStatus status,
            @RequestParam(required = false) String q) {
        Long effectiveBranchId = branchId != null ? branchId : BranchReadScope.resolveReadBranchId();
        return ResponseEntity.ok(trackingService.listSerials(
                context.getTenantId(), context.getCompanyId(), effectiveBranchId, itemId, status, q));
    }
}
