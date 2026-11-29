package com.erp.business.finance.controller;

import com.erp.business.finance.dto.AccountGroupResponse;
import com.erp.business.finance.dto.AccountResponse;
import com.erp.business.finance.dto.CreateAccountGroupRequest;
import com.erp.business.finance.dto.CreateAccountRequest;
import com.erp.business.finance.dto.UpdateAccountRequest;
import com.erp.business.finance.service.ChartOfAccountsService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/finance/chart-of-accounts")
@RequiredArgsConstructor
@RequiresModule("FINANCE")
public class ChartOfAccountsController {

    private final ChartOfAccountsService coaService;
    private final BusinessContextAccessor context;

    @GetMapping("/tree")
    public ResponseEntity<List<AccountGroupResponse>> getTree() {
        return ResponseEntity.ok(coaService.getTree(context.getTenantId(), context.getCompanyId()));
    }

    @GetMapping("/groups")
    public ResponseEntity<List<AccountGroupResponse>> getAllGroups() {
        return ResponseEntity.ok(coaService.getAllGroups(context.getTenantId(), context.getCompanyId()));
    }

    @GetMapping("/accounts")
    public ResponseEntity<List<AccountResponse>> getAllAccounts() {
        return ResponseEntity.ok(coaService.getAllAccounts(context.getTenantId(), context.getCompanyId()));
    }

    @GetMapping("/accounts/{id}")
    public ResponseEntity<AccountResponse> getAccountById(@PathVariable Long id) {
        return ResponseEntity.ok(coaService.getAccountById(context.getTenantId(), context.getCompanyId(), id));
    }

    @PostMapping("/accounts")
    public ResponseEntity<AccountResponse> createAccount(@Valid @RequestBody CreateAccountRequest request) {
        AccountResponse response = coaService.createAccount(
                context.getTenantId(), context.getCompanyId(), request, context.getUserId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/accounts/branch-till")
    public ResponseEntity<AccountResponse> createBranchTill(
            @RequestParam Long branchId,
            @RequestParam(required = false) String branchCode,
            @RequestParam(required = false) String branchName) {
        AccountResponse response = coaService.createBranchTillAccount(
                context.getTenantId(), context.getCompanyId(), branchId, branchCode, branchName, context.getUserId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/accounts/{id}")
    public ResponseEntity<AccountResponse> updateAccount(@PathVariable Long id, @RequestBody UpdateAccountRequest request) {
        return ResponseEntity.ok(coaService.updateAccount(
                context.getTenantId(), context.getCompanyId(), id, request, context.getUserId()));
    }

    @PostMapping("/groups")
    public ResponseEntity<AccountGroupResponse> createGroup(@Valid @RequestBody CreateAccountGroupRequest request) {
        AccountGroupResponse response = coaService.createGroup(
                context.getTenantId(), context.getCompanyId(), request, context.getUserId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/seed-nepal-coa")
    public ResponseEntity<Void> seedStandardNepalCoa(@org.springframework.web.bind.annotation.RequestParam(required = false) com.erp.business.finance.service.CoaTemplateType templateType) {
        coaService.seedCoa(context.getTenantId(), context.getCompanyId(), templateType, context.getUserId());
        return ResponseEntity.ok().build();
    }

    @GetMapping("/templates")
    public ResponseEntity<List<com.erp.business.finance.service.CoaTemplateType>> getAvailableTemplates() {
        return ResponseEntity.ok(List.of(com.erp.business.finance.service.CoaTemplateType.values()));
    }
}

