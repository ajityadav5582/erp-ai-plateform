package com.erp.business.reports.tax.vat;

import com.erp.business.reports.export.VatReportExportService;
import com.erp.business.reports.shared.ReportBranchSupport;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.security.annotation.RequiresModule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@Slf4j
@RestController
@RequestMapping("/api/v1/reports/tax/vat-summary")
@RequiredArgsConstructor
@RequiresModule("REPORTS")
public class VatSummaryReportController {

    private final VatSummaryReportService service;
    private final VatReportExportService exportService;
    private final BusinessContextAccessor context;

    private BranchScopeGuard branchScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    private FiscalYearScopeGuard fiscalYearScopeGuard;

    @Autowired(required = false)
    public void setFiscalYearScopeGuard(FiscalYearScopeGuard fiscalYearScopeGuard) {
        this.fiscalYearScopeGuard = fiscalYearScopeGuard;
    }

    @GetMapping
    public ResponseEntity<VatSummaryReportResponse> getMonthlySummary(
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long resolvedFyId = fiscalYearScopeGuard != null
                ? fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId)
                : context.resolveReadFiscalYearId(fiscalYearId);
        return ResponseEntity.ok(service.getMonthlySummary(tenantId, companyId, resolvedFyId, resolvedBranchId));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {
        try {
            Long tenantId = context.getTenantId();
            Long companyId = context.getCompanyId();
            Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
            Long resolvedFyId = fiscalYearScopeGuard != null
                    ? fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId)
                    : context.resolveReadFiscalYearId(fiscalYearId);
            VatSummaryReportResponse report = service.getMonthlySummary(
                    tenantId, companyId, resolvedFyId, resolvedBranchId);
            byte[] bytes = exportService.exportVatSummaryExcel(report);
            String safeFy = (report.fiscalYearCode() != null ? report.fiscalYearCode() : "fy")
                    .replaceAll("[^a-zA-Z0-9_-]", "-");
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=vat-summary-" + safeFy + ".xlsx")
                    .contentType(MediaType.parseMediaType(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(bytes);
        } catch (Exception ex) {
            log.error("Failed to generate VAT Summary Excel export", ex);
            String json = "{\"error\":\"" + ex.getMessage().replace("\"", "\\\"")
                    + "\",\"code\":\"EXPORT_FAILED\"}";
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(json.getBytes(StandardCharsets.UTF_8));
        }
    }
}
