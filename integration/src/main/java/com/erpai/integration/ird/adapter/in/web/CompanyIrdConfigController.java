package com.erpai.integration.ird.adapter.in.web;

import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erpai.integration.ird.adapter.in.web.dto.CompanyIrdConfigResponse;
import com.erpai.integration.ird.adapter.in.web.dto.ConfigureCompanyIrdRequest;
import com.erpai.integration.ird.application.CompanyIrdConfigApplicationService;
import com.erpai.integration.ird.config.IntegrationAccessGuard;
import com.erpai.integration.ird.domain.CompanyIrdConfig;
import com.erpai.integration.ird.domain.SellerPan;
import com.erpai.integration.ird.port.out.CompanyIrdConfigRepositoryPort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/ird/company-config")
public class CompanyIrdConfigController {

    private final CompanyIrdConfigApplicationService service;
    private final CompanyIrdConfigRepositoryPort repositoryPort;
    private final IntegrationAccessGuard accessGuard;

    public CompanyIrdConfigController(CompanyIrdConfigApplicationService service,
                                     CompanyIrdConfigRepositoryPort repositoryPort,
                                     IntegrationAccessGuard accessGuard) {
        this.service = service;
        this.repositoryPort = repositoryPort;
        this.accessGuard = accessGuard;
    }

    @GetMapping
    @RequiresPermission("COMPANY_VIEW")
    public ResponseEntity<CompanyIrdConfigResponse> get(
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId") Long companyId) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(companyId);
        return repositoryPort.findByTenantIdAndCompanyId(effectiveTenantId, authorizedCompanyId)
                .map(this::toResponse)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    @RequiresPermission("COMPANY_UPDATE")
    public ResponseEntity<CompanyIrdConfigResponse> configure(
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId") Long companyId,
            @RequestBody ConfigureCompanyIrdRequest request) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(companyId);
        CompanyIrdConfig config = service.configure(
                effectiveTenantId, authorizedCompanyId,
                SellerPan.of(request.sellerPan()),
                request.apiUsername(),
                request.apiPassword(),
                request.environment());
        return ResponseEntity.ok(toResponse(config));
    }

    @PutMapping
    @RequiresPermission("COMPANY_UPDATE")
    public ResponseEntity<CompanyIrdConfigResponse> update(
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId") Long companyId,
            @RequestBody ConfigureCompanyIrdRequest request) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(companyId);
        CompanyIrdConfig config = service.update(
                effectiveTenantId, authorizedCompanyId,
                SellerPan.of(request.sellerPan()),
                request.apiUsername(),
                request.apiPassword(),
                request.environment());
        return ResponseEntity.ok(toResponse(config));
    }

    @PostMapping("/verify")
    @RequiresPermission("COMPANY_UPDATE")
    public ResponseEntity<Map<String, Object>> verify(
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId") Long companyId) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(companyId);
        boolean ok = service.verify(effectiveTenantId, authorizedCompanyId);
        return ResponseEntity.ok(Map.of("verified", ok));
    }

    @PostMapping("/activate-cbms")
    @RequiresPermission("COMPANY_UPDATE")
    public ResponseEntity<CompanyIrdConfigResponse> activateCbms(
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId") Long companyId) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(companyId);
        CompanyIrdConfig config = repositoryPort.findByTenantIdAndCompanyId(effectiveTenantId, authorizedCompanyId)
                .orElseThrow(() -> new ResourceNotFoundException("IRD configuration", authorizedCompanyId));
        config.activateCbms();
        return ResponseEntity.ok(toResponse(repositoryPort.save(config)));
    }

    @PostMapping("/deactivate-cbms")
    @RequiresPermission("COMPANY_UPDATE")
    public ResponseEntity<CompanyIrdConfigResponse> deactivateCbms(
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId") Long companyId) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(companyId);
        CompanyIrdConfig config = repositoryPort.findByTenantIdAndCompanyId(effectiveTenantId, authorizedCompanyId)
                .orElseThrow(() -> new ResourceNotFoundException("IRD configuration", authorizedCompanyId));
        config.deactivateCbms();
        return ResponseEntity.ok(toResponse(repositoryPort.save(config)));
    }

    private CompanyIrdConfigResponse toResponse(CompanyIrdConfig c) {
        return new CompanyIrdConfigResponse(
                c.getId(), c.getTenantId(), c.getCompanyId(),
                c.getSellerPan().value(), c.getApiUsername(), c.getEnvironment(),
                c.isCbmsActive(), c.getVerificationStatus(), c.getLastVerifiedAt(),
                c.getLastErrorMessage(), c.getCreatedAt(), c.getUpdatedAt());
    }
}
