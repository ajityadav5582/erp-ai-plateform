package com.erp.business.inventory.interfaces.rest;

import com.erp.business.inventory.report.StockReportService;
import com.erp.business.inventory.report.dto.StockAlertDto;
import com.erp.business.inventory.shared.security.InventoryPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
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
 * Stock balance alert endpoints for low-stock and negative-stock monitoring.
 */
@RestController
@RequestMapping("/api/v1/inventory/stock-balances")
@RequiredArgsConstructor
@RequiresModule({"INVENTORY", "POS", "PROCUREMENT"})
public class StockBalanceController {

    private final StockReportService stockReportService;
    private final BusinessContextAccessor context;

    /**
     * Returns stock balance alerts where {@code onHandQty <= reorderLevel} or {@code onHandQty < 0},
     * scoped to the caller's tenant, company, and authorized branch.
     */
    @GetMapping("/alerts")
    @RequiresPermission(value = {
            InventoryPermissions.INVENTORY_VIEW,
            "REPORT_VIEW",
            "POS_TRANSACTION_VIEW"
    }, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<List<StockAlertDto>> getStockAlerts(
            @RequestParam(required = false) Long branchId) {
        Long effectiveBranchId = branchId != null
                ? branchId
                : com.erp.platform.common.tenancy.BranchReadScope.resolveReadBranchId();
        return ResponseEntity.ok(stockReportService.findAlerts(
                context.getTenantId(),
                context.getCompanyId(),
                effectiveBranchId));
    }
}
