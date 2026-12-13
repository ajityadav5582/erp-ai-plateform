package com.erp.business.inventory.report;

import com.erp.business.inventory.report.dto.TvaVarianceReportResponse;
import com.erp.platform.business.context.BusinessContextAccessor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/inventory/reports")
public class TvaVarianceReportController {
    private final TvaVarianceReportService service;
    private final BusinessContextAccessor context;

    public TvaVarianceReportController(TvaVarianceReportService service, BusinessContextAccessor context) {
        this.service = service;
        this.context = context;
    }

    @GetMapping("/tva-variance")
    public ResponseEntity<TvaVarianceReportResponse> get(
            @RequestParam Long branchId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam Long fiscalYearId,
            @RequestParam Instant fromDate,
            @RequestParam Instant toDate,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(defaultValue = "false") boolean onlyWithVariance) {
        return ResponseEntity.ok(service.generate(branchId, warehouseId, fiscalYearId, fromDate, toDate, categoryId, onlyWithVariance));
    }
}
