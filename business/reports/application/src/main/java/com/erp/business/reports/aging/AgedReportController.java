package com.erp.business.reports.aging;

import com.erp.business.reports.shared.ReportBranchSupport;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Controller for Working Capital Aging Reports:
 * - Aged Receivables (उधारो असुली उमेर विश्लेषण)
 * - Aged Payables (साहु भुक्तानी उमेर विश्लेषण)
 */
@RestController
@RequestMapping("/api/v1/reports/aging")
@RequiredArgsConstructor
@RequiresModule("REPORTS")
public class AgedReportController {

    private final AgedReportService agedReportService;
    private final BusinessContextAccessor context;

    private BranchScopeGuard branchScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @GetMapping("/receivables")
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<AgedReceivablesResponse> getAgedReceivables(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            @RequestParam(required = false) Long branchId
    ) {
        Long effectiveCompanyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveStrictBranch(branchScopeGuard, branchId);
        return ResponseEntity.ok(agedReportService.generateAgedReceivables(
                context.getTenantId(), effectiveCompanyId, asOfDate, resolvedBranchId));
    }

    @GetMapping("/payables")
    @RequiresPermission("REPORT_VIEW")
    public ResponseEntity<AgedPayablesResponse> getAgedPayables(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            @RequestParam(required = false) Long branchId
    ) {
        Long effectiveCompanyId = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveStrictBranch(branchScopeGuard, branchId);
        return ResponseEntity.ok(agedReportService.generateAgedPayables(
                context.getTenantId(), effectiveCompanyId, asOfDate, resolvedBranchId));
    }
}

