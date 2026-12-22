package com.erp.business.reports.vat.annex7;

import com.erp.business.reports.export.VatReportExportService;
import com.erp.business.reports.shared.ReportBranchSupport;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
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

/**
 * Controller for IRD Annex 7 Purchase Return / Debit Note Register (खरिद फिर्ता खाता).
 */
@RestController
@RequestMapping("/api/v1/reports/vat/annex-7")
@RequiredArgsConstructor
@RequiresModule("REPORTS")
public class DebitNoteRegisterController {

    private final DebitNoteRegisterService service;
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

    public ResponseEntity<Annex7DebitNoteResponse> getDebitNotes(
            Long companyId, Long fiscalYearId, Integer nepaliMonth, Long branchId) {
        return getDebitNotes(companyId, fiscalYearId, nepaliMonth, branchId, false);
    }

    @GetMapping
    public ResponseEntity<Annex7DebitNoteResponse> getDebitNotes(
            @RequestParam(name = "companyId", required = false) Long companyId,
            @RequestParam(name = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(name = "nepaliMonth", required = false) Integer nepaliMonth,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long cid = context.getCompanyId();
        Long resolvedBranchId = resolveBranch(branchId, includeAllBranches);
        Long fy = resolveFiscalYearFilter(fiscalYearId);
        return ResponseEntity.ok(service.generateReport(tenantId, cid, fy, nepaliMonth, resolvedBranchId));
    }

    public ResponseEntity<byte[]> exportExcel(
            Long companyId, Long fiscalYearId, Integer nepaliMonth, Long branchId) {
        return exportExcel(companyId, fiscalYearId, nepaliMonth, branchId, false);
    }

    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(name = "companyId", required = false) Long companyId,
            @RequestParam(name = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(name = "nepaliMonth", required = false) Integer nepaliMonth,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long cid = context.getCompanyId();
        Long resolvedBranchId = resolveBranch(branchId, includeAllBranches);
        Long fy = resolveFiscalYearFilter(fiscalYearId);
        Annex7DebitNoteResponse response = service.generateReport(tenantId, cid, fy, nepaliMonth, resolvedBranchId);
        byte[] bytes = exportService.exportAnnex7Excel(response);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=annex-7-debit-notes.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    public ResponseEntity<byte[]> exportPdf(
            Long companyId, Long fiscalYearId, Integer nepaliMonth, Long branchId) {
        return exportPdf(companyId, fiscalYearId, nepaliMonth, branchId, false);
    }

    @GetMapping("/export/pdf")
    public ResponseEntity<byte[]> exportPdf(
            @RequestParam(name = "companyId", required = false) Long companyId,
            @RequestParam(name = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(name = "nepaliMonth", required = false) Integer nepaliMonth,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long cid = context.getCompanyId();
        Long resolvedBranchId = resolveBranch(branchId, includeAllBranches);
        Long fy = resolveFiscalYearFilter(fiscalYearId);
        Annex7DebitNoteResponse response = service.generateReport(tenantId, cid, fy, nepaliMonth, resolvedBranchId);
        byte[] bytes = exportService.exportAnnex7Pdf(response);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=annex-7-debit-notes.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    private Long resolveBranch(Long requestedBranchId, boolean includeAllBranches) {
        return ReportBranchSupport.resolveBranch(branchScopeGuard, requestedBranchId, includeAllBranches);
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
}
