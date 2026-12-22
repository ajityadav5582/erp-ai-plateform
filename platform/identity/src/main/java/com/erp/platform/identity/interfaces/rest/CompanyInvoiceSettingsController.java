package com.erp.platform.identity.interfaces.rest;

import com.erp.platform.common.context.RequestContext;
import com.erp.platform.identity.application.CompanyInvoiceSettingsService;
import com.erp.platform.identity.application.CurrentTenantProvider;
import com.erp.platform.identity.application.dto.CompanyInvoiceSettingsResponse;
import com.erp.platform.identity.application.dto.UpdateCompanyInvoiceSettingsRequest;
import com.erp.platform.identity.application.security.IdentityPermissions;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/identity/company-invoice-settings")
@RequiredArgsConstructor
public class CompanyInvoiceSettingsController {

    private final CompanyInvoiceSettingsService settingsService;
    private final CompanyRepository companyRepository;
    private final CurrentTenantProvider currentTenantProvider;

    @GetMapping
    @RequiresPermission(IdentityPermissions.INVOICE_SETTINGS_VIEW)
    public ResponseEntity<CompanyInvoiceSettingsResponse> getSettings() {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        String companyIdHeader = RequestContext.getCompanyId();
        if (companyIdHeader == null || companyIdHeader.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        Long companyId = Long.valueOf(companyIdHeader.trim());
        CompanyInvoiceSettingsResponse settings = settingsService.getSettings(tenantId, companyId);
        return ResponseEntity.ok(settings);
    }

    @PutMapping
    @RequiresPermission(IdentityPermissions.INVOICE_SETTINGS_UPDATE)
    public ResponseEntity<CompanyInvoiceSettingsResponse> updateSettings(
            @Valid @RequestBody UpdateCompanyInvoiceSettingsRequest request) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        String companyIdHeader = RequestContext.getCompanyId();
        if (companyIdHeader == null || companyIdHeader.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        Long companyId = Long.valueOf(companyIdHeader.trim());
        CompanyInvoiceSettingsResponse settings = settingsService.upsertSettings(tenantId, companyId, request);
        log.info("INVOICE_SETTINGS_UPDATE: companyId={}, tenantId={}, format={}",
                companyId, tenantId, request.defaultFormat());
        return ResponseEntity.ok(settings);
    }
}
