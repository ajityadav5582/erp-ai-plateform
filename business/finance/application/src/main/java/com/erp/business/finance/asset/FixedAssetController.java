package com.erp.business.finance.asset;

import com.erp.business.finance.asset.dto.*;
import com.erp.business.finance.domain.DepreciationPool;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/finance/fixed-assets")
@RequiredArgsConstructor
@RequiresModule("FINANCE")
public class FixedAssetController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final FixedAssetService assetService;
    private final BusinessContextAccessor context;

    private FixedAssetExportService exportService;

    @Autowired(required = false)
    public void setExportService(FixedAssetExportService exportService) {
        this.exportService = exportService;
    }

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

    @GetMapping("/depreciation-schedule")
    public ResponseEntity<List<DepreciationScheduleResponse>> getDepreciationSchedule(
            @RequestParam(required = false) String fiscalYearCode
    ) {
        return ResponseEntity.ok(assetService.calculateDepreciationSchedule(
                context.getTenantId(), context.getCompanyId(), fiscalYearCode));
    }

    @GetMapping("/depreciation-runs")
    public ResponseEntity<List<DepreciationRunItemResponse>> listDepreciationRuns() {
        return ResponseEntity.ok(assetService.listDepreciationRuns(
                context.getTenantId(), context.getCompanyId()));
    }

    @GetMapping("/annex-5")
    public ResponseEntity<Annex5ScheduleResponse> getAnnex5Schedule(
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) Long branchId
    ) {
        return ResponseEntity.ok(assetService.calculateAnnex5Schedule(
                context.getTenantId(), context.getCompanyId(), fiscalYearId, branchId));
    }

    @GetMapping("/annex-5/export/excel")
    public ResponseEntity<byte[]> exportAnnex5Excel(
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) Long branchId
    ) {
        Annex5ScheduleResponse report = assetService.calculateAnnex5Schedule(
                context.getTenantId(), context.getCompanyId(), fiscalYearId, branchId);
        FixedAssetExportService svc = exportService != null ? exportService : new FixedAssetExportService();
        byte[] bytes = svc.exportAnnex5Excel(report);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=annex-5-tax-depreciation.xlsx")
                .contentType(XLSX_MEDIA_TYPE)
                .body(bytes);
    }

    @PostMapping("/post-depreciation")
    public ResponseEntity<DepreciationRunResponse> postDepreciation(
            @RequestParam(required = false) String fiscalYearCode,
            @RequestParam(required = false) Long branchId
    ) {
        return ResponseEntity.ok(assetService.postDepreciationVoucher(
                context.getTenantId(), context.getCompanyId(), fiscalYearCode, branchId));
    }

    @PostMapping("/depreciation-runs/{runId:\\d+}/undo")
    public ResponseEntity<DepreciationRunItemResponse> undoDepreciationRun(@PathVariable Long runId) {
        return ResponseEntity.ok(assetService.undoDepreciationRun(
                context.getTenantId(), context.getCompanyId(), runId));
    }

    @GetMapping("/{id:\\d+}")
    public ResponseEntity<FixedAssetResponse> getAssetById(@PathVariable Long id) {
        return ResponseEntity.ok(assetService.getAssetById(context.getTenantId(), context.getCompanyId(), id));
    }

    @PutMapping("/{id:\\d+}")
    public ResponseEntity<FixedAssetResponse> updateAsset(
            @PathVariable Long id,
            @Valid @RequestBody UpdateFixedAssetRequest request
    ) {
        return ResponseEntity.ok(assetService.updateAsset(
                context.getTenantId(), context.getCompanyId(), id, request));
    }

    @PostMapping("/{id:\\d+}/dispose")
    public ResponseEntity<FixedAssetResponse> disposeAsset(
            @PathVariable Long id,
            @Valid @RequestBody DisposeFixedAssetRequest request
    ) {
        return ResponseEntity.ok(assetService.disposeAsset(context.getTenantId(), context.getCompanyId(), id, request));
    }
}
