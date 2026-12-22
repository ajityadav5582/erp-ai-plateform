package com.erp.business.procurement.reports.purchasebook;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.security.annotation.RequiresModule;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController("procurementPurchaseBookController")
@RequestMapping("/api/v1/procurement/reports/purchase-book")
@RequiredArgsConstructor
@RequiresModule("PROCUREMENT")
public class PurchaseBookController {

    private final PurchaseBookService service;
    private final BusinessContextAccessor context;

    private FiscalYearScopeGuard fiscalYearScopeGuard;

    @Autowired(required = false)
    public void setFiscalYearScopeGuard(FiscalYearScopeGuard fiscalYearScopeGuard) {
        this.fiscalYearScopeGuard = fiscalYearScopeGuard;
    }

    @GetMapping
    public ResponseEntity<PurchaseBookResponse> get(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) String startDateNp,
            @RequestParam(required = false) String endDateNp,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {

        Long tenantId = context.getTenantId();
        Long cid = resolveCompanyId(companyId);
        Long resolvedFiscalYearId = resolveReadFiscalYearId(fiscalYearId);
        // Ordering is embedded in the native repository query (ORDER BY pi.invoice_date DESC, pi.id DESC);
        // passing a camelCase Sort property on a native SQL query causes an invalid column name error.
        Pageable pageable = PageRequest.of(page, size);
        PurchaseBookResponse resp = service.getPurchaseBook(tenantId, cid, resolvedFiscalYearId, startDateNp, endDateNp, supplierId,
                branchId, includeAllBranches, pageable);
        return ResponseEntity.ok(resp);
    }

    @GetMapping("/export-excel")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) String startDateNp,
            @RequestParam(required = false) String endDateNp,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {

        Long tenantId = context.getTenantId();
        Long cid = resolveCompanyId(companyId);
        Long resolvedFiscalYearId = resolveReadFiscalYearId(fiscalYearId);
        byte[] bytes = service.exportExcel(tenantId, cid, resolvedFiscalYearId, startDateNp, endDateNp, supplierId,
                branchId, includeAllBranches);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=purchase-book-annex8.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @GetMapping("/export-csv")
    public ResponseEntity<String> exportCsv(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) String startDateNp,
            @RequestParam(required = false) String endDateNp,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {

        Long tenantId = context.getTenantId();
        Long cid = resolveCompanyId(companyId);
        Long resolvedFiscalYearId = resolveReadFiscalYearId(fiscalYearId);
        String csv = service.exportCsv(tenantId, cid, resolvedFiscalYearId, startDateNp, endDateNp, supplierId,
                branchId, includeAllBranches);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=purchase-book-annex8.csv")
                .contentType(MediaType.TEXT_PLAIN)
                .body(csv);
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
