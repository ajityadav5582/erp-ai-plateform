package com.erp.business.pos.reports.salesbook;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;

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

    public SalesBookController(SalesBookService service, BusinessContextAccessor context) {
        this.service = service;
        this.context = context;
    }

    @GetMapping
    public List<SalesBookRow> get(@RequestParam(required = false) Long companyId) {
        Long targetCompanyId = resolveCompanyId(companyId);
        return service.fetch(targetCompanyId);
    }

    private Long resolveCompanyId(Long requestedCompanyId) {
        Long sessionCompanyId = context.getCompanyId();
        if (sessionCompanyId != null && requestedCompanyId != null && !sessionCompanyId.equals(requestedCompanyId)) {
            throw new IllegalArgumentException("Requested companyId does not match authenticated session company");
        }
        return sessionCompanyId != null ? sessionCompanyId : requestedCompanyId;
    }
}
