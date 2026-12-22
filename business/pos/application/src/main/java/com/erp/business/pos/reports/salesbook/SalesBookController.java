package com.erp.business.pos.reports.salesbook;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.security.annotation.RequiresModule;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController("posSalesBookController")
@RequestMapping("/api/v1/pos/reports/sales-book")
@RequiresModule("POS")
public class SalesBookController {

    private final SalesBookService service;
    private final BusinessContextAccessor context;

    private FiscalYearScopeGuard fiscalYearScopeGuard;

    @Autowired(required = false)
    public void setFiscalYearScopeGuard(FiscalYearScopeGuard fiscalYearScopeGuard) {
        this.fiscalYearScopeGuard = fiscalYearScopeGuard;
    }

    public SalesBookController(SalesBookService service, BusinessContextAccessor context) {
        this.service = service;
        this.context = context;
    }

    public List<SalesBookRow> get(Long companyId) {
        return get(companyId, null, null, false);
    }

    public List<SalesBookRow> get(Long companyId, Long branchId, boolean includeAllBranches) {
        return get(companyId, null, branchId, includeAllBranches);
    }

    @GetMapping
    public List<SalesBookRow> get(@RequestParam(required = false) Long companyId,
                                  @RequestParam(required = false) Long fiscalYearId,
                                  @RequestParam(required = false) Long branchId,
                                  @RequestParam(defaultValue = "false") boolean includeAllBranches) {
        Long targetCompanyId = resolveCompanyId(companyId);
        Long resolvedFiscalYearId = resolveReadFiscalYearId(fiscalYearId);
        return service.fetch(context.getTenantId(), targetCompanyId, resolvedFiscalYearId, branchId, includeAllBranches);
    }

    private Long resolveReadFiscalYearId(Long requestedFiscalYearId) {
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
        return context.findReadFiscalYearId();
    }

    private Long resolveCompanyId(Long requestedCompanyId) {
        Long sessionCompanyId = context.getCompanyId();
        if (sessionCompanyId != null && requestedCompanyId != null && !sessionCompanyId.equals(requestedCompanyId)) {
            throw new IllegalArgumentException("Requested companyId does not match authenticated session company");
        }
        return sessionCompanyId != null ? sessionCompanyId : requestedCompanyId;
    }
}
