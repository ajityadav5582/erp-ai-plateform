package com.erp.business.inventory.transfer;

import com.erp.business.inventory.domain.StockTransferStatus;
import com.erp.business.inventory.shared.security.InventoryPermissions;
import com.erp.business.inventory.transfer.dto.CreateStockTransferRequest;
import com.erp.business.inventory.transfer.dto.StockTransferResponse;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping({"/api/v1/inventory/stock-transfers", "/api/v1/inventory/transfers"})
@RequiredArgsConstructor
@RequiresModule("INVENTORY")
public class StockTransferController {

    private final StockTransferService transferService;
    private final BusinessContextAccessor context;

    @PostMapping
    @RequiresPermission(InventoryPermissions.STOCK_TRANSFER_CREATE)
    public ResponseEntity<StockTransferResponse> createTransfer(
            @Valid @RequestBody CreateStockTransferRequest request) {
        return ResponseEntity.ok(transferService.createTransfer(context.getTenantId(), context.getCompanyId(), request));
    }

    @PostMapping("/{id}/dispatch")
    @RequiresPermission(InventoryPermissions.STOCK_TRANSFER_DISPATCH)
    public ResponseEntity<StockTransferResponse> dispatchTransfer(@PathVariable Long id) {
        return ResponseEntity.ok(transferService.dispatchTransfer(context.getTenantId(), context.getCompanyId(), id));
    }

    @PostMapping("/{id}/receive")
    @RequiresPermission(InventoryPermissions.STOCK_TRANSFER_RECEIVE)
    public ResponseEntity<StockTransferResponse> receiveTransfer(@PathVariable Long id) {
        return ResponseEntity.ok(transferService.receiveTransfer(context.getTenantId(), context.getCompanyId(), id));
    }

    @PostMapping("/{id}/cancel")
    @RequiresPermission(InventoryPermissions.STOCK_TRANSFER_CANCEL)
    public ResponseEntity<StockTransferResponse> cancelTransfer(
            @PathVariable Long id,
            @RequestParam(value = "reason", required = false) String reason,
            @RequestBody(required = false) Map<String, String> body) {
        String effectiveReason = (reason != null && !reason.isBlank())
                ? reason
                : (body != null ? body.get("reason") : null);
        return ResponseEntity.ok(transferService.cancelTransfer(
                context.getTenantId(), context.getCompanyId(), id, effectiveReason));
    }

    @GetMapping("/{id}")
    @RequiresPermission(InventoryPermissions.STOCK_TRANSFER_VIEW)
    public ResponseEntity<StockTransferResponse> getTransfer(@PathVariable Long id) {
        return ResponseEntity.ok(transferService.getTransferById(context.getTenantId(), context.getCompanyId(), id));
    }

    @GetMapping
    @RequiresPermission(InventoryPermissions.STOCK_TRANSFER_VIEW)
    public ResponseEntity<Page<StockTransferResponse>> listTransfers(
            @RequestParam(required = false) Long sourceWarehouseId,
            @RequestParam(required = false) Long destinationWarehouseId,
            @RequestParam(required = false) StockTransferStatus status,
            @RequestParam(required = false) String term,
            @RequestParam(defaultValue = "false") boolean includeAllBranches,
            Pageable pageable) {
        return ResponseEntity.ok(transferService.listTransfers(
                context.getTenantId(), context.getCompanyId(),
                sourceWarehouseId, destinationWarehouseId, status, term, includeAllBranches, pageable));
    }
}

