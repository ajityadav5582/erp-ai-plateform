package com.erp.business.finance.controller;

import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.dto.GeneralLedgerReportResponse;
import com.erp.business.finance.dto.SubledgerStatementResponse;
import com.erp.business.finance.service.GeneralLedgerService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/finance/ledger")
@RequiredArgsConstructor
@RequiresModule("FINANCE")
public class GeneralLedgerController {

    private final GeneralLedgerService ledgerService;
    private final BusinessContextAccessor context;

    @GetMapping
    public ResponseEntity<GeneralLedgerReportResponse> getLedger(
            @RequestParam Long accountId,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate
    ) {
        return ResponseEntity.ok(ledgerService.getAccountLedger(
                context.getTenantId(), context.getCompanyId(), accountId, branchId, fromDate, toDate));
    }

    @GetMapping("/accounts/{accountId}")
    public ResponseEntity<GeneralLedgerReportResponse> getAccountLedger(
            @PathVariable Long accountId,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate
    ) {
        return ResponseEntity.ok(ledgerService.getAccountLedger(
                context.getTenantId(), context.getCompanyId(), accountId, branchId, fromDate, toDate));
    }

    @GetMapping("/subledger")
    public ResponseEntity<SubledgerStatementResponse> getSubledgerStatement(
            @RequestParam SubledgerType subledgerType,
            @RequestParam Long subledgerId,
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate
    ) {
        return ResponseEntity.ok(ledgerService.getSubledgerStatement(
                context.getTenantId(), context.getCompanyId(),
                subledgerType, subledgerId, accountId, branchId, fromDate, toDate));
    }
}

