package com.erp.business.finance.controller;

import com.erp.business.finance.dto.CompanyFinanceConfigResponse;
import com.erp.business.finance.dto.UpdateFinanceConfigRequest;
import com.erp.business.finance.service.CompanyFinanceConfigService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance/config")
@RequiredArgsConstructor
@RequiresModule("FINANCE")
public class CompanyFinanceConfigController {

    private final CompanyFinanceConfigService configService;
    private final BusinessContextAccessor context;

    @GetMapping
    public ResponseEntity<CompanyFinanceConfigResponse> getConfig() {
        return ResponseEntity.ok(configService.getConfig(context.getTenantId(), context.getCompanyId()));
    }

    @PutMapping
    public ResponseEntity<CompanyFinanceConfigResponse> updateConfig(@Valid @RequestBody UpdateFinanceConfigRequest request) {
        return ResponseEntity.ok(configService.updateConfig(
                context.getTenantId(), context.getCompanyId(), request, context.getUserId()));
    }
}

