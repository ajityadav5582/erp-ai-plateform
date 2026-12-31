package com.erp.business.reports.tax.irdaudit;

import com.erp.business.reports.shared.ReportBranchSupport;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.Annexure13Response;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.BalanceConfirmationResponse;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.OneLakhPartiesResponse;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.PartyOptionDto;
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

import java.math.BigDecimal;
import java.util.List;

/**
 * REST endpoints for Nepal IRD Audit Pack (One Lakh Above Party, Annexure 13, Party Balance Confirmation).
 */
@RestController
@RequestMapping("/api/v1/reports/tax/ird-audit")
@RequiredArgsConstructor
@RequiresModule("REPORTS")
public class IrdAuditController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final IrdAuditReportService service;
    private final IrdAuditExportService exportService;
    private final BusinessContextAccessor context;

    private BranchScopeGuard branchScopeGuard;
    private FiscalYearScopeGuard fiscalYearScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Autowired(required = false)
    public void setFiscalYearScopeGuard(FiscalYearScopeGuard fiscalYearScopeGuard) {
        this.fiscalYearScopeGuard = fiscalYearScopeGuard;
    }

    @GetMapping("/one-lakh-parties")
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<OneLakhPartiesResponse> getOneLakhParties(
            @RequestParam(name = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(name = "threshold", required = false, defaultValue = "100000") BigDecimal threshold,
            @RequestParam(name = "partyType", required = false, defaultValue = "ALL") String partyType,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long fy = resolveFiscalYearFilter(fiscalYearId);

        return ResponseEntity.ok(service.getOneLakhParties(
                tenantId, companyId, fy, threshold, partyType, resolvedBranchId));
    }

    @GetMapping("/one-lakh-parties/export/excel")
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<byte[]> exportOneLakhPartiesExcel(
            @RequestParam(name = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(name = "threshold", required = false, defaultValue = "100000") BigDecimal threshold,
            @RequestParam(name = "partyType", required = false, defaultValue = "ALL") String partyType,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long fy = resolveFiscalYearFilter(fiscalYearId);

        OneLakhPartiesResponse report = service.getOneLakhParties(
                tenantId, companyId, fy, threshold, partyType, resolvedBranchId);
        byte[] bytes = exportService.exportOneLakhPartiesExcel(report);
        String filename = "one-lakh-above-parties-" + safeFilenamePart(report.fiscalYearCode(), fy) + ".xlsx";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(XLSX_MEDIA_TYPE)
                .body(bytes);
    }

    @GetMapping("/annexure-13")
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<Annexure13Response> getAnnexure13(
            @RequestParam(name = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long fy = resolveFiscalYearFilter(fiscalYearId);

        return ResponseEntity.ok(service.getAnnexure13(tenantId, companyId, fy, resolvedBranchId));
    }

    @GetMapping("/annexure-13/export/excel")
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<byte[]> exportAnnexure13Excel(
            @RequestParam(name = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long fy = resolveFiscalYearFilter(fiscalYearId);

        Annexure13Response report = service.getAnnexure13(tenantId, companyId, fy, resolvedBranchId);
        byte[] bytes = exportService.exportAnnexure13Excel(report);
        String filename = "annexure-13-" + safeFilenamePart(report.fiscalYearCode(), fy) + ".xlsx";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(XLSX_MEDIA_TYPE)
                .body(bytes);
    }

    @GetMapping("/annexure-13/export/csv")
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<byte[]> exportAnnexure13Csv(
            @RequestParam(name = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long fy = resolveFiscalYearFilter(fiscalYearId);

        Annexure13Response report = service.getAnnexure13(tenantId, companyId, fy, resolvedBranchId);
        byte[] bytes = exportService.exportAnnexure13Csv(report);
        String filename = "annexure-13-" + safeFilenamePart(report.fiscalYearCode(), fy) + ".csv";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(bytes);
    }

    @GetMapping("/balance-confirmation")
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<BalanceConfirmationResponse> getBalanceConfirmation(
            @RequestParam(name = "partyType") String partyType,
            @RequestParam(name = "partyId") Long partyId,
            @RequestParam(name = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long fy = resolveFiscalYearFilter(fiscalYearId);

        return ResponseEntity.ok(service.getBalanceConfirmation(
                tenantId, companyId, partyType, partyId, fy, resolvedBranchId));
    }

    @GetMapping("/balance-confirmation/export/pdf")
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<byte[]> exportBalanceConfirmationPdf(
            @RequestParam(name = "partyType") String partyType,
            @RequestParam(name = "partyId") Long partyId,
            @RequestParam(name = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long fy = resolveFiscalYearFilter(fiscalYearId);

        BalanceConfirmationResponse letter = service.getBalanceConfirmation(
                tenantId, companyId, partyType, partyId, fy, resolvedBranchId);
        byte[] bytes = exportService.exportBalanceConfirmationPdf(List.of(letter));
        String filename = "balance-confirmation-"
                + partyType.toLowerCase() + "-" + partyId + "-"
                + safeFilenamePart(letter.fiscalYearCode(), fy) + ".pdf";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    @GetMapping("/balance-confirmation/bulk/pdf")
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<byte[]> exportBulkBalanceConfirmationPdf(
            @RequestParam(name = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(name = "partyType", required = false, defaultValue = "ALL") String partyType,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long fy = resolveFiscalYearFilter(fiscalYearId);

        List<BalanceConfirmationResponse> letters = service.getBulkBalanceConfirmations(
                tenantId, companyId, fy, partyType, resolvedBranchId);
        byte[] bytes = exportService.exportBalanceConfirmationPdf(letters);
        String filename = "balance-confirmations-bulk-" + safeFilenamePart(null, fy) + ".pdf";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    @GetMapping("/parties")
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<List<PartyOptionDto>> listParties(
            @RequestParam(name = "partyType", required = false, defaultValue = "ALL") String partyType) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        return ResponseEntity.ok(service.listParties(tenantId, companyId, partyType));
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

    private String safeFilenamePart(String fiscalYearCode, Long fy) {
        String raw = (fiscalYearCode != null && !fiscalYearCode.isBlank())
                ? fiscalYearCode.trim()
                : String.valueOf(fy != null ? fy : "fy");
        return raw.replaceAll("[^A-Za-z0-9_-]", "-");
    }
}
