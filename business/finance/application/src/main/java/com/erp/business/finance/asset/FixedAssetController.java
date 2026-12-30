package com.erp.business.finance.asset;

import com.erp.business.finance.asset.dto.*;
import com.erp.business.finance.domain.DepreciationPool;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/finance/fixed-assets")
@RequiredArgsConstructor
@RequiresModule("FINANCE")
public class FixedAssetController {

    private final FixedAssetService assetService;
    private final BusinessContextAccessor context;

    @PostMapping({"", "/"})
    public ResponseEntity<FixedAssetResponse> createAsset(@Valid @RequestBody CreateFixedAssetRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(assetService.createAsset(context.getTenantId(), context.getCompanyId(), request));
    }

    @GetMapping({"", "/"})
    public ResponseEntity<List<FixedAssetResponse>> listAssets(
            @RequestParam(required = false) DepreciationPool pool
    ) {
        return ResponseEntity.ok(assetService.listAssets(context.getTenantId(), context.getCompanyId(), pool));
    }

    @GetMapping("/{id}")
    public ResponseEntity<FixedAssetResponse> getAssetById(@PathVariable Long id) {
        return ResponseEntity.ok(assetService.getAssetById(context.getTenantId(), context.getCompanyId(), id));
    }

    @PostMapping("/{id}/dispose")
    public ResponseEntity<FixedAssetResponse> disposeAsset(
            @PathVariable Long id,
            @Valid @RequestBody DisposeFixedAssetRequest request
    ) {
        return ResponseEntity.ok(assetService.disposeAsset(context.getTenantId(), context.getCompanyId(), id, request));
    }

    @GetMapping("/depreciation-schedule")
    public ResponseEntity<List<DepreciationScheduleResponse>> getDepreciationSchedule(
            @RequestParam(required = false) String fiscalYearCode
    ) {
        return ResponseEntity.ok(assetService.calculateDepreciationSchedule(
                context.getTenantId(), context.getCompanyId(), fiscalYearCode));
    }

    @PostMapping("/post-depreciation")
    public ResponseEntity<DepreciationRunResponse> postDepreciation(
            @RequestParam(required = false) String fiscalYearCode,
            @RequestParam(required = false) Long branchId
    ) {
        return ResponseEntity.ok(assetService.postDepreciationVoucher(
                context.getTenantId(), context.getCompanyId(), fiscalYearCode, branchId));
    }
}

