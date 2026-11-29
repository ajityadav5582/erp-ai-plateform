package com.erp.business.finance.controller;

import com.erp.business.finance.dto.BankReconciliationLineResponse;
import com.erp.business.finance.dto.BankReconciliationStatementResponse;
import com.erp.business.finance.dto.BatchReconcileRequest;
import com.erp.business.finance.dto.ReconcileLineRequest;
import com.erp.business.finance.service.BankReconciliationService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * REST controller for Bank Reconciliation Statement (बैंक हिसाब मिलान / BRS).
 */
@RestController
@RequestMapping("/api/v1/finance/reconciliation")
@RequiredArgsConstructor
@RequiresModule("FINANCE")
public class BankReconciliationController {

    private final BankReconciliationService reconciliationService;
    private final BusinessContextAccessor context;

    @GetMapping("/statement")
    public ResponseEntity<BankReconciliationStatementResponse> getStatement(
            @RequestParam("accountId") Long accountId,
            @RequestParam(value = "asOfDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            @RequestParam(value = "reconciled", required = false) Boolean reconciled) {
        return ResponseEntity.ok(reconciliationService.getStatement(
                context.getTenantId(), context.getCompanyId(), accountId, asOfDate, reconciled));
    }

    @PostMapping("/lines/reconcile")
    public ResponseEntity<BankReconciliationLineResponse> reconcileLine(
            @Valid @RequestBody ReconcileLineRequest request,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(reconciliationService.reconcileLine(
                context.getTenantId(), context.getCompanyId(), request, actor));
    }

    @PostMapping("/lines/{id}/unreconcile")
    public ResponseEntity<BankReconciliationLineResponse> unreconcileLine(
            @PathVariable("id") Long id,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(reconciliationService.unreconcileLine(
                context.getTenantId(), context.getCompanyId(), id, actor));
    }

    @PostMapping("/batch-reconcile")
    public ResponseEntity<List<BankReconciliationLineResponse>> batchReconcile(
            @Valid @RequestBody BatchReconcileRequest request,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(reconciliationService.batchReconcile(
                context.getTenantId(), context.getCompanyId(), request, actor));
    }
}

