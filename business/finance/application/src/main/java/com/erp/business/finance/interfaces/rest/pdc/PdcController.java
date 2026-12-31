package com.erp.business.finance.interfaces.rest.pdc;

import com.erp.business.finance.application.pdc.PdcDtos.BouncePdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.CancelPdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.ClearPdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.CreatePdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.DepositPdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.PdcChequeResponse;
import com.erp.business.finance.application.pdc.PdcDtos.PdcPageResponse;
import com.erp.business.finance.application.pdc.PdcDtos.PdcSummaryResponse;
import com.erp.business.finance.application.pdc.PdcService;
import com.erp.business.finance.domain.pdc.PdcDirection;
import com.erp.business.finance.domain.pdc.PdcStatus;
import com.erp.business.finance.shared.security.FinancePermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for Post-Dated Cheque (PDC) Register & lifecycle management.
 */
@RestController
@RequestMapping("/api/v1/finance/pdc")
@RequiredArgsConstructor
@RequiresModule("FINANCE")
public class PdcController {

    private final PdcService pdcService;
    private final BusinessContextAccessor context;

    @GetMapping("/summary")
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public ResponseEntity<PdcSummaryResponse> getSummary(
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches
    ) {
        return ResponseEntity.ok(pdcService.getSummary(
                context.getTenantId(), context.getCompanyId(), branchId, includeAllBranches));
    }

    @GetMapping({"", "/"})
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public ResponseEntity<PdcPageResponse> listPdcs(
            @RequestParam(name = "direction", required = false) PdcDirection direction,
            @RequestParam(name = "status", required = false) PdcStatus status,
            @RequestParam(name = "dueFilter", required = false, defaultValue = "ALL") String dueFilter,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "includeAllBranches", defaultValue = "false") boolean includeAllBranches,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(pdcService.listPdcs(
                context.getTenantId(), context.getCompanyId(),
                direction, status, dueFilter, search, branchId, includeAllBranches, page, size));
    }

    @PostMapping({"", "/"})
    @RequiresPermission(FinancePermissions.FINANCE_CREATE)
    public ResponseEntity<PdcChequeResponse> createStandalone(@Valid @RequestBody CreatePdcRequest request) {
        PdcChequeResponse created = pdcService.createStandalone(
                context.getTenantId(), context.getCompanyId(), request, context.getUserId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/{id:\\d+}/deposit")
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public ResponseEntity<PdcChequeResponse> depositPdc(
            @PathVariable("id") Long id,
            @RequestBody(required = false) DepositPdcRequest request
    ) {
        return ResponseEntity.ok(pdcService.depositPdc(
                context.getTenantId(), context.getCompanyId(), id, request, context.getUserId()));
    }

    @PostMapping("/{id:\\d+}/clear")
    @RequiresPermission(FinancePermissions.FINANCE_POST)
    public ResponseEntity<PdcChequeResponse> clearPdc(
            @PathVariable("id") Long id,
            @RequestBody(required = false) ClearPdcRequest request
    ) {
        return ResponseEntity.ok(pdcService.clearPdc(
                context.getTenantId(), context.getCompanyId(), id, request, context.getUserId()));
    }

    @PostMapping("/{id:\\d+}/bounce")
    @RequiresPermission(FinancePermissions.FINANCE_CANCEL)
    public ResponseEntity<PdcChequeResponse> bouncePdc(
            @PathVariable("id") Long id,
            @Valid @RequestBody BouncePdcRequest request
    ) {
        return ResponseEntity.ok(pdcService.bouncePdc(
                context.getTenantId(), context.getCompanyId(), id, request, context.getUserId()));
    }

    @PostMapping("/{id:\\d+}/cancel")
    @RequiresPermission(FinancePermissions.FINANCE_CANCEL)
    public ResponseEntity<PdcChequeResponse> cancelPdc(
            @PathVariable("id") Long id,
            @RequestBody(required = false) CancelPdcRequest request
    ) {
        return ResponseEntity.ok(pdcService.cancelPdc(
                context.getTenantId(), context.getCompanyId(), id, request, context.getUserId()));
    }
}
