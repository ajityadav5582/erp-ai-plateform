package com.erp.business.reports.vat.annex10;

import com.erp.business.reports.export.VatReportExportService;
import com.erp.business.reports.shared.ReportBranchSupport;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.security.annotation.RequiresModule;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports/vat/annex-10")
@RequiredArgsConstructor
@RequiresModule("REPORTS")
public class VatReturnController {

    private final VatReturnService service;
    private final VatReportExportService exportService;
    private final BusinessContextAccessor context;

    private BranchScopeGuard branchScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @GetMapping
    public ResponseEntity<VatReturnResponse> get(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam int nepaliMonth,
            @RequestParam(required = false) Long branchId) {
        Long tenantId = context.getTenantId();
        Long cid = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveStrictBranch(branchScopeGuard, branchId);
        Long fy = context.getFiscalYearId();
        return ResponseEntity.ok(service.compute(tenantId, cid, fy, nepaliMonth, resolvedBranchId));
    }

    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam int nepaliMonth,
            @RequestParam(required = false) Long branchId) {
        Long tenantId = context.getTenantId();
        Long cid = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveStrictBranch(branchScopeGuard, branchId);
        Long fy = context.getFiscalYearId();
        VatReturnResponse response = service.compute(tenantId, cid, fy, nepaliMonth, resolvedBranchId);
        byte[] bytes = exportService.exportAnnex10Excel(response, "Company " + cid, "", "FY " + fy);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=annex-10-vat-return.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @GetMapping("/export/pdf")
    public ResponseEntity<byte[]> exportPdf(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam int nepaliMonth,
            @RequestParam(required = false) Long branchId) {
        Long tenantId = context.getTenantId();
        Long cid = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveStrictBranch(branchScopeGuard, branchId);
        Long fy = context.getFiscalYearId();
        VatReturnResponse response = service.compute(tenantId, cid, fy, nepaliMonth, resolvedBranchId);
        byte[] bytes = exportService.exportAnnex10Pdf(response, "Company " + cid, "", "FY " + fy);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=annex-10-vat-return.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }
}
