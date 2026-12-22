package com.erp.business.sales.register;

import com.erp.business.sales.register.dto.SalesRegisterResponse;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.security.annotation.RequiresModule;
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
 * Sales register endpoint: the VAT-201 figures for a period, net of credit notes.
 *
 * <p>Authorisation lives on the service via {@code @RequiresPermission}. The
 * controller only reads the authenticated tenant and company, so a caller cannot
 * widen its own scope through the payload.
 */
@RestController
@RequestMapping("/api/v1/sales/register")
@RequiredArgsConstructor
@RequiresModule("SALES")
public class SalesRegisterController {

    private final SalesRegisterService salesRegisterService;
    private final BusinessContextAccessor context;

    private FiscalYearScopeGuard fiscalYearScopeGuard;

    @Autowired(required = false)
    public void setFiscalYearScopeGuard(FiscalYearScopeGuard fiscalYearScopeGuard) {
        this.fiscalYearScopeGuard = fiscalYearScopeGuard;
    }

    public ResponseEntity<SalesRegisterResponse> getRegister(LocalDate from, LocalDate to) {
        return getRegister(from, to, null, null, false);
    }

    public ResponseEntity<SalesRegisterResponse> getRegister(
            LocalDate from, LocalDate to, Long branchId, boolean includeAllBranches) {
        return getRegister(from, to, null, branchId, includeAllBranches);
    }

    @GetMapping
    public ResponseEntity<SalesRegisterResponse> getRegister(
            @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {
        Long resolvedFy = resolveReadFiscalYearId(fiscalYearId);
        return ResponseEntity.ok(salesRegisterService.getRegister(
                context.getTenantId(), context.getCompanyId(), resolvedFy,
                from, to, branchId, includeAllBranches));
    }

    private Long resolveReadFiscalYearId(Long requestedFiscalYearId) {
        if (fiscalYearScopeGuard != null) {
            return fiscalYearScopeGuard.resolveReadFiscalYearId(requestedFiscalYearId);
        }
        Long resolved = context.resolveReadFiscalYearId(requestedFiscalYearId);
        if (resolved != null && resolved > 0) {
            return resolved;
        }
        return context.findFiscalYearId();
    }
}
