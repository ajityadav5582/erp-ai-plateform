package com.erp.platform.identity.interfaces.rest;

import com.erp.platform.common.context.RequestContext;
import com.erp.platform.identity.application.CompanyInvoiceSettingsService;
import com.erp.platform.identity.application.CurrentTenantProvider;
import com.erp.platform.identity.application.dto.CompanyInvoiceSettingsResponse;
import com.erp.platform.identity.application.dto.UpdateCompanyInvoiceSettingsRequest;
import com.erp.platform.identity.application.dto.UpdateStampSignatureRequest;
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
    public ResponseEntity<CompanyInvoiceSettingsResponse> getSettings(
            @RequestParam(required = false) Long companyId) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        Long resolvedCompanyId = resolveCompanyId(companyId);
        if (resolvedCompanyId == null) {
            return ResponseEntity.badRequest().build();
        }
        CompanyInvoiceSettingsResponse settings = settingsService.getSettings(tenantId, resolvedCompanyId);
        return ResponseEntity.ok(settings);
    }

    @PutMapping
    @RequiresPermission(IdentityPermissions.INVOICE_SETTINGS_UPDATE)
    public ResponseEntity<CompanyInvoiceSettingsResponse> updateSettings(
            @RequestParam(required = false) Long companyId,
            @Valid @RequestBody UpdateCompanyInvoiceSettingsRequest request) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        Long resolvedCompanyId = resolveCompanyId(companyId);
        if (resolvedCompanyId == null) {
            return ResponseEntity.badRequest().build();
        }
        CompanyInvoiceSettingsResponse settings = settingsService.upsertSettings(tenantId, resolvedCompanyId, request);
        log.info("INVOICE_SETTINGS_UPDATE: companyId={}, tenantId={}, format={}",
                resolvedCompanyId, tenantId, request.defaultFormat());
        return ResponseEntity.ok(settings);
    }

    @PutMapping("/stamp-signature")
    @RequiresPermission(IdentityPermissions.INVOICE_SETTINGS_UPDATE)
    public ResponseEntity<CompanyInvoiceSettingsResponse> updateStampSignature(
            @RequestParam(required = false) Long companyId,
            @Valid @RequestBody UpdateStampSignatureRequest request) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        Long resolvedCompanyId = resolveCompanyId(companyId);
        if (resolvedCompanyId == null) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(settingsService.updateStampSignature(tenantId, resolvedCompanyId, request));
    }

    @DeleteMapping("/stamp-signature")
    @RequiresPermission(IdentityPermissions.INVOICE_SETTINGS_UPDATE)
    public ResponseEntity<CompanyInvoiceSettingsResponse> deleteStampSignature(
            @RequestParam(required = false) Long companyId,
            @RequestParam(defaultValue = "ALL") String target) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        Long resolvedCompanyId = resolveCompanyId(companyId);
        if (resolvedCompanyId == null) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(settingsService.deleteStampSignature(tenantId, resolvedCompanyId, target));
    }

    private Long resolveCompanyId(Long companyIdParam) {
        if (companyIdParam != null && companyIdParam > 0) {
            return companyIdParam;
        }
        String companyIdHeader = RequestContext.getCompanyId();
        if (companyIdHeader == null || companyIdHeader.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(companyIdHeader.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
