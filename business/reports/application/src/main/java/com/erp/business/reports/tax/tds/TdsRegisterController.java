package com.erp.business.reports.tax.tds;

import com.erp.business.reports.shared.ReportBranchSupport;
import com.erp.platform.security.annotation.RequiresModule;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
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
 * Controller for Nepal e-TDS Withholding Register (कर कट्टी प्रतिवेदन - आयकर ऐन २०५८).
 */
@RestController
@RequestMapping("/api/v1/reports/tax/tds-register")
@RequiredArgsConstructor
@RequiresModule("REPORTS")
public class TdsRegisterController {

    private final TdsRegisterService service;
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

    public ResponseEntity<TdsRegisterResponse> getTdsRegister(
            Long companyId, Long fiscalYearId, Integer nepaliMonth,
            LocalDate fromDate, LocalDate toDate, Long supplierId, Long branchId) {
        return getTdsRegister(companyId, fiscalYearId, nepaliMonth, fromDate, toDate, supplierId, branchId, false);
    }

    @GetMapping
    public ResponseEntity<TdsRegisterResponse> getTdsRegister(
            @RequestParam(name = "companyId", required = false) Long companyId,
            @RequestParam(name = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(name = "nepaliMonth", required = false) Integer nepaliMonth,
            @RequestParam(name = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(name = "supplierId", required = false) Long supplierId,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches) {

        Long tenantId = context.getTenantId();
        Long cid = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long fy = resolveFiscalYearFilter(fiscalYearId);

        return ResponseEntity.ok(service.generateReport(tenantId, cid, fy, nepaliMonth, fromDate, toDate, supplierId, resolvedBranchId));
    }
}

