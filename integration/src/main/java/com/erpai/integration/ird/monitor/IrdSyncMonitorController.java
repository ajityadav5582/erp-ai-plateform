package com.erpai.integration.ird.monitor;

import com.erp.platform.security.annotation.RequiresPermission;
import com.erpai.integration.ird.config.IntegrationAccessGuard;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/integration/ird")
public class IrdSyncMonitorController {

    private final IrdSyncMonitorService service;
    private final IntegrationAccessGuard accessGuard;

    public IrdSyncMonitorController(IrdSyncMonitorService service, IntegrationAccessGuard accessGuard) {
        this.service = service;
        this.accessGuard = accessGuard;
    }

    @GetMapping("/companies/{companyId}/sync-status")
    @RequiresPermission("COMPANY_VIEW")
    public SyncStatusDto syncStatus(@PathVariable("companyId") Long companyId) {
        Long tenantId = accessGuard.resolveTenantId(null);
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(companyId);
        return service.status(tenantId, authorizedCompanyId);
    }

    @GetMapping("/companies/{companyId}/failures")
    @RequiresPermission("COMPANY_VIEW")
    public List<com.erpai.integration.ird.outbox.entity.IrdSyncOutboxEntity> failures(@PathVariable("companyId") Long companyId) {
        Long tenantId = accessGuard.resolveTenantId(null);
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(companyId);
        return service.failures(tenantId, authorizedCompanyId);
    }

    @PostMapping("/outbox/{outboxId}/retry-now")
    @RequiresPermission("COMPANY_UPDATE")
    public void retryNow(@PathVariable("outboxId") UUID outboxId) {
        Long tenantId = accessGuard.resolveTenantId(null);
        service.retryNow(tenantId, outboxId);
    }

    @PostMapping("/companies/{companyId}/retry-all-failed")
    @RequiresPermission("COMPANY_UPDATE")
    public void retryAllFailed(@PathVariable("companyId") Long companyId) {
        Long tenantId = accessGuard.resolveTenantId(null);
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(companyId);
        service.retryAllFailed(tenantId, authorizedCompanyId);
    }
}
