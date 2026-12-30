package com.erpai.integration.payment.adapter.in.web;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.shared.payment.PaymentIntentRequest;
import com.erp.platform.shared.payment.PaymentIntentResponse;
import com.erp.platform.shared.payment.PaymentSourceType;
import com.erpai.integration.ird.config.IntegrationAccessGuard;
import com.erpai.integration.payment.adapter.in.web.dto.PaymentConfigResponse;
import com.erpai.integration.payment.adapter.in.web.dto.UpsertPaymentConfigRequest;
import com.erpai.integration.payment.application.PaymentConfigService;
import com.erpai.integration.payment.application.PaymentOrchestrationService;
import com.erpai.integration.payment.domain.TenantPaymentConfig;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/integration/payments/config")
@RequiredArgsConstructor
public class PaymentConfigController {

    private final PaymentConfigService configService;
    private final PaymentOrchestrationService orchestrationService;
    private final IntegrationAccessGuard accessGuard;
    private final BusinessContextAccessor context;

    @GetMapping
    @RequiresPermission("COMPANY_VIEW")
    public ResponseEntity<List<PaymentConfigResponse>> list(
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId") Long companyId,
            @RequestParam(name = "branchId", required = false) Long branchId) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(companyId);
        return ResponseEntity.ok(configService.listConfigs(effectiveTenantId, authorizedCompanyId, branchId));
    }

    @PutMapping
    @RequiresPermission("COMPANY_UPDATE")
    public ResponseEntity<PaymentConfigResponse> upsert(
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId") Long companyId,
            @Valid @RequestBody UpsertPaymentConfigRequest request) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(companyId);
        return ResponseEntity.ok(configService.upsertConfig(
                effectiveTenantId, authorizedCompanyId, request, context.getUserId()));
    }

    @PostMapping("/{id:\\d+}/test")
    @RequiresPermission("COMPANY_UPDATE")
    public ResponseEntity<PaymentConfigResponse> testConfig(
            @PathVariable("id") Long id,
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId") Long companyId) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(companyId);
        return ResponseEntity.ok(configService.testConfig(
                effectiveTenantId, authorizedCompanyId, id, context.getUserId()));
    }

    @PostMapping("/{id:\\d+}/smoke-test")
    @RequiresPermission("COMPANY_UPDATE")
    public ResponseEntity<PaymentIntentResponse> smokeTest(
            @PathVariable("id") Long id,
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId") Long companyId) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(companyId);
        TenantPaymentConfig cfg = configService.getRequiredConfig(effectiveTenantId, authorizedCompanyId, id);

        PaymentIntentRequest intentRequest = new PaymentIntentRequest(
                effectiveTenantId,
                authorizedCompanyId,
                cfg.getBranchId(),
                cfg.getProvider(),
                PaymentSourceType.ADMIN_SMOKE_TEST,
                cfg.getId(),
                new BigDecimal("10.00"),
                "NPR",
                "SMOKE-" + cfg.getId() + "-" + UUID.randomUUID(),
                "Admin gateway smoke test (NPR 10.00)",
                null,
                null,
                "Smoke Test",
                null,
                context.getUserId()
        );
        return ResponseEntity.ok(orchestrationService.initiatePayment(intentRequest));
    }
}
