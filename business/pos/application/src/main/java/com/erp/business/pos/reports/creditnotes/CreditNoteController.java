package com.erp.business.pos.reports.creditnotes;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/pos/reports/credit-notes")
@RequiresModule("POS")
public class CreditNoteController {

    private final CreditNoteService service;
    private final BusinessContextAccessor context;

    public CreditNoteController(CreditNoteService service, BusinessContextAccessor context) {
        this.service = service;
        this.context = context;
    }

    public List<CreditNoteRow> get(Long companyId) {
        return get(companyId, null, false);
    }

    @GetMapping
    public List<CreditNoteRow> get(@RequestParam(required = false) Long companyId,
                                   @RequestParam(required = false) Long branchId,
                                   @RequestParam(defaultValue = "false") boolean includeAllBranches) {
        Long targetCompanyId = resolveCompanyId(companyId);
        return service.fetch(targetCompanyId, branchId, includeAllBranches);
    }

    private Long resolveCompanyId(Long requestedCompanyId) {
        Long sessionCompanyId = context.getCompanyId();
        if (sessionCompanyId != null && requestedCompanyId != null && !sessionCompanyId.equals(requestedCompanyId)) {
            throw new IllegalArgumentException("Requested companyId does not match authenticated session company");
        }
        return sessionCompanyId != null ? sessionCompanyId : requestedCompanyId;
    }
}
