package com.erp.business.inventory.adjustment;

import com.erp.business.inventory.adjustment.dto.CreateStockAdjustmentRequest;
import com.erp.business.inventory.adjustment.dto.StockAdjustmentResponse;
import com.erp.business.inventory.domain.StockAdjustmentStatus;
import com.erp.business.inventory.shared.security.InventoryPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/inventory/adjustments")
@RequiredArgsConstructor
@RequiresModule("INVENTORY")
public class StockAdjustmentController {

    private static final String BASE_PATH = "/api/v1/inventory/adjustments";

    private final StockAdjustmentService stockAdjustmentService;
    private final BusinessContextAccessor context;

    @PostMapping
    @RequiresPermission(InventoryPermissions.INVENTORY_ADJUST)
    public ResponseEntity<StockAdjustmentResponse> createAdjustment(
            @Valid @RequestBody CreateStockAdjustmentRequest request,
            UriComponentsBuilder uriBuilder) {
        StockAdjustmentResponse response = stockAdjustmentService.createAdjustment(
                context.getTenantId(), context.getCompanyId(), request);

        return ResponseEntity
                .created(uriBuilder.path(BASE_PATH + "/{id}").buildAndExpand(response.id()).toUri())
                .body(response);
    }

    @GetMapping("/{id}")
    @RequiresPermission(InventoryPermissions.INVENTORY_VIEW)
    public ResponseEntity<StockAdjustmentResponse> getAdjustmentById(@PathVariable Long id) {
        return ResponseEntity.ok(stockAdjustmentService.getAdjustmentById(
                context.getTenantId(), context.getCompanyId(), id));
    }

    @GetMapping
    @RequiresPermission(InventoryPermissions.INVENTORY_VIEW)
    public ResponseEntity<Page<StockAdjustmentResponse>> listAdjustments(
            @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ResponseEntity.ok(stockAdjustmentService.listAdjustments(
                context.getTenantId(), context.getCompanyId(), pageable));
    }

    @GetMapping("/search")
    @RequiresPermission(InventoryPermissions.INVENTORY_VIEW)
    public ResponseEntity<Page<StockAdjustmentResponse>> searchAdjustments(
            @RequestParam("term") String term,
            @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ResponseEntity.ok(stockAdjustmentService.searchAdjustments(
                context.getTenantId(), context.getCompanyId(), term, pageable));
    }

    @GetMapping("/by-warehouse")
    @RequiresPermission(InventoryPermissions.INVENTORY_VIEW)
    public ResponseEntity<Page<StockAdjustmentResponse>> listByWarehouse(
            @RequestParam("warehouseId") Long warehouseId,
            @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ResponseEntity.ok(stockAdjustmentService.listAdjustmentsByWarehouse(
                context.getTenantId(), context.getCompanyId(), warehouseId, pageable));
    }

    @GetMapping("/by-status")
    @RequiresPermission(InventoryPermissions.INVENTORY_VIEW)
    public ResponseEntity<Page<StockAdjustmentResponse>> listByStatus(
            @RequestParam("status") StockAdjustmentStatus status,
            @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ResponseEntity.ok(stockAdjustmentService.listAdjustmentsByStatus(
                context.getTenantId(), context.getCompanyId(), status, pageable));
    }

    @PostMapping("/{id}/post")
    @RequiresPermission(InventoryPermissions.INVENTORY_ADJUST)
    public ResponseEntity<StockAdjustmentResponse> postAdjustment(@PathVariable Long id) {
        return ResponseEntity.ok(stockAdjustmentService.postAdjustment(
                context.getTenantId(), context.getCompanyId(), id));
    }

    @PostMapping("/{id}/cancel")
    @RequiresPermission(InventoryPermissions.INVENTORY_ADJUST)
    public ResponseEntity<StockAdjustmentResponse> cancelAdjustment(@PathVariable Long id) {
        return ResponseEntity.ok(stockAdjustmentService.cancelAdjustment(
                context.getTenantId(), context.getCompanyId(), id));
    }
}

