package com.erp.business.pos.audit.inspector;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.security.annotation.RequiresModule;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/pos/auditor")
@RequiresModule("POS")
public class AuditorController {

    private final AuditorService service;
    private final BusinessContextAccessor context;

    private BranchScopeGuard branchScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    public AuditorController(AuditorService service, BusinessContextAccessor context) {
        this.service = service;
        this.context = context;
    }

    public Map<String, Object> bills(Long companyId, LocalDate from, LocalDate to) {
        return bills(companyId, null, false, from, to);
    }

    @GetMapping("/bills")
    public Map<String, Object> bills(@RequestParam(required = false) Long companyId,
                                     @RequestParam(required = false) Long branchId,
                                     @RequestParam(defaultValue = "false") boolean includeAllBranches,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.bills(resolveCompanyId(companyId), resolveBranch(branchId, includeAllBranches), from, to);
    }

    public List<Map<String, Object>> voids(Long companyId, LocalDate from, LocalDate to) {
        return voids(companyId, null, false, from, to);
    }

    @GetMapping("/voids")
    public List<Map<String, Object>> voids(@RequestParam(required = false) Long companyId,
                                           @RequestParam(required = false) Long branchId,
                                           @RequestParam(defaultValue = "false") boolean includeAllBranches,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.voids(resolveCompanyId(companyId), resolveBranch(branchId, includeAllBranches), from, to);
    }

    public List<Map<String, Object>> auditTrail(Long companyId, LocalDate from, LocalDate to) {
        return auditTrail(companyId, null, false, from, to);
    }

    @GetMapping("/audit-trail")
    public List<Map<String, Object>> auditTrail(@RequestParam(required = false) Long companyId,
                                                @RequestParam(required = false) Long branchId,
                                                @RequestParam(defaultValue = "false") boolean includeAllBranches,
                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.auditTrail(resolveCompanyId(companyId), resolveBranch(branchId, includeAllBranches), from, to);
    }

    public List<Map<String, Object>> cbmsLogs(Long companyId, LocalDate from, LocalDate to) {
        return cbmsLogs(companyId, null, false, from, to);
    }

    @GetMapping("/cbms-logs")
    public List<Map<String, Object>> cbmsLogs(@RequestParam(required = false) Long companyId,
                                              @RequestParam(required = false) Long branchId,
                                              @RequestParam(defaultValue = "false") boolean includeAllBranches,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.cbmsLogs(resolveCompanyId(companyId), resolveBranch(branchId, includeAllBranches), from, to);
    }

    public ResponseEntity<byte[]> dossier(Long companyId, LocalDate from, LocalDate to) throws Exception {
        return dossier(companyId, null, false, from, to);
    }

    @GetMapping("/dossier")
    public ResponseEntity<byte[]> dossier(@RequestParam(required = false) Long companyId,
                                          @RequestParam(required = false) Long branchId,
                                          @RequestParam(defaultValue = "false") boolean includeAllBranches,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) throws Exception {
        byte[] zip = service.dossier(resolveCompanyId(companyId), resolveBranch(branchId, includeAllBranches), from, to);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"tax-inspector-dossier.zip\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(zip);
    }

    private Long resolveCompanyId(Long requestedCompanyId) {
        Long sessionCompanyId = context.getCompanyId();
        if (sessionCompanyId != null && requestedCompanyId != null && !sessionCompanyId.equals(requestedCompanyId)) {
            throw new IllegalArgumentException("Requested companyId does not match authenticated session company");
        }
        return sessionCompanyId != null ? sessionCompanyId : requestedCompanyId;
    }

    private Long resolveBranch(Long requestedBranchId, boolean includeAllBranches) {
        if (branchScopeGuard != null) {
            return branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(requestedBranchId, includeAllBranches);
        }
        if (includeAllBranches) {
            if (!(BranchReadScope.resolveReadPolicy() instanceof BranchReadScope.BranchReadPolicy.CompanyWide)) {
                throw new UnauthorizedBranchAccessException(
                        "Company-wide consolidated view requires Head Office / company-wide admin privileges");
            }
            return null;
        }
        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch == null) {
            throw new MissingBranchContextException();
        }
        if (requestedBranchId != null && !selectedBranch.equals(requestedBranchId)) {
            throw new UnauthorizedBranchAccessException(
                    "Branch " + requestedBranchId + " does not match selected branch " + selectedBranch);
        }
        return selectedBranch;
    }
}
