package com.erp.business.reports.vat.annex5;

import com.erp.business.reports.export.VatReportExportService;
import com.erp.business.reports.shared.ReportBranchSupport;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for Government of Nepal IRD Annex 5 Sales Book (अनुसूची ५ - बिक्री खाता).
 * Compliant with Nepal VAT Rules 2052, Rule 23(1).
 */
@RestController("vatAnnex5SalesBookController")
@RequestMapping("/api/v1/reports/vat/annex-5")
@RequiredArgsConstructor
@RequiresModule("REPORTS")
public class SalesBookController {

    private final SalesBookService salesBookService;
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

    private Long resolveFiscalYearFilter(Long requestedFiscalYearId) {
        if (fiscalYearScopeGuard != null) {
            return fiscalYearScopeGuard.resolveReadFiscalYearId(requestedFiscalYearId);
        }
        if (requestedFiscalYearId != null) {
            if (requestedFiscalYearId <= 0) {
                throw FiscalYearOperationException.invalidId(String.valueOf(requestedFiscalYearId));
            }
            Long resolved = context.resolveReadFiscalYearId(requestedFiscalYearId);
            return (resolved != null && resolved > 0) ? resolved : requestedFiscalYearId;
        }
        Long resolved = context.findReadFiscalYearId();
        if (resolved != null && resolved > 0) {
            return resolved;
        }
        return context.getFiscalYearId();
    }

    public ResponseEntity<Annex5SalesBookResponse> getAnnex5(
            Long companyId, Long fiscalYearId, Integer nepaliMonth, Long branchId) {
        return getAnnex5(companyId, fiscalYearId, nepaliMonth, branchId, false);
    }

    @GetMapping
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<Annex5SalesBookResponse> getAnnex5(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) Integer nepaliMonth,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {

        Long effectiveCompanyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long resolvedFyId = resolveFiscalYearFilter(fiscalYearId);
        Annex5SalesBookResponse response = salesBookService.generateReport(
                context.getTenantId(), effectiveCompanyId, resolvedFyId, nepaliMonth, resolvedBranchId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/export/excel")
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) Integer nepaliMonth,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {

        Long effectiveCompanyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long resolvedFyId = resolveFiscalYearFilter(fiscalYearId);
        Annex5SalesBookResponse response = salesBookService.generateReport(
                context.getTenantId(), effectiveCompanyId, resolvedFyId, nepaliMonth, resolvedBranchId);
        byte[] bytes = exportService.exportAnnex5Excel(response);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=annex-5-sales-book.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @GetMapping("/export/pdf")
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<byte[]> exportPdf(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) Integer nepaliMonth,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {

        Long effectiveCompanyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long resolvedFyId = resolveFiscalYearFilter(fiscalYearId);
        Annex5SalesBookResponse response = salesBookService.generateReport(
                context.getTenantId(), effectiveCompanyId, resolvedFyId, nepaliMonth, resolvedBranchId);
        byte[] bytes = exportService.exportAnnex5Pdf(response);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=annex-5-sales-book.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }
}
