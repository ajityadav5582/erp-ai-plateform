package com.erp.business.reports.tax.excise;

import com.erp.business.reports.shared.ReportBranchSupport;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.security.annotation.RequiresModule;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Nepal IRD self-release Excise Duty reports:
 * Schedule 4ङ (Monthly Excise Return Worksheet), Schedule 4घ (Sales Register), and Schedule 4ग (Purchase Register).
 */
@RestController
@RequestMapping("/api/v1/reports/tax/excise")
@RequiresModule("REPORTS")
@RequiredArgsConstructor
public class ExciseReportController {

    private final ExciseReportService exciseReportService;
    private final BusinessContextAccessor context;
    private final FiscalYearScopeGuard fiscalYearScopeGuard;
    private final BranchScopeGuard branchScopeGuard;

    @GetMapping("/worksheet")
    public ResponseEntity<ExciseReturnWorksheetResponse> getWorksheet(
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) Integer bsYear,
            @RequestParam int bsMonth,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long fy = fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId);
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        return ResponseEntity.ok(
                exciseReportService.getWorksheet(tenantId, companyId, fy, bsYear, bsMonth, resolvedBranchId));
    }

    @GetMapping("/sales-register")
    public ResponseEntity<ExciseSalesRegisterResponse> getSalesRegister(
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) Integer bsYear,
            @RequestParam int bsMonth,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long fy = fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId);
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        return ResponseEntity.ok(
                exciseReportService.getSalesRegister(tenantId, companyId, fy, bsYear, bsMonth, resolvedBranchId));
    }

    @GetMapping("/purchase-register")
    public ResponseEntity<ExcisePurchaseRegisterResponse> getPurchaseRegister(
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) Integer bsYear,
            @RequestParam int bsMonth,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long fy = fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId);
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        return ResponseEntity.ok(
                exciseReportService.getPurchaseRegister(tenantId, companyId, fy, bsYear, bsMonth, resolvedBranchId));
    }
}
