package com.erpai.integration.payment.adapter.in.web;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.shared.payment.EnabledPaymentProviderSummary;
import com.erp.platform.shared.payment.PaymentIntentRequest;
import com.erp.platform.shared.payment.PaymentIntentResponse;
import com.erp.platform.shared.payment.PaymentStatusResponse;
import com.erpai.integration.ird.config.IntegrationAccessGuard;
import com.erpai.integration.payment.adapter.in.web.dto.InitiatePaymentHttpRequest;
import com.erpai.integration.payment.application.PaymentOrchestrationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/integration/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentOrchestrationService orchestrationService;
    private final IntegrationAccessGuard accessGuard;
    private final BusinessContextAccessor context;

    @GetMapping("/enabled")
    public ResponseEntity<List<EnabledPaymentProviderSummary>> getEnabledProviders(
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId", required = false) Long companyId,
            @RequestParam(name = "branchId", required = false) Long branchId) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long targetCompanyId = companyId != null ? companyId : context.getCompanyId();
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(targetCompanyId);
        return ResponseEntity.ok(
                orchestrationService.getEnabledProvidersForBranch(effectiveTenantId, authorizedCompanyId, branchId));
    }

    @PostMapping("/initiate")
    public ResponseEntity<PaymentIntentResponse> initiate(
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId", required = false) Long companyId,
            @Valid @RequestBody InitiatePaymentHttpRequest request) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long targetCompanyId = companyId != null ? companyId : context.getCompanyId();
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(targetCompanyId);

        PaymentIntentRequest command = new PaymentIntentRequest(
                effectiveTenantId,
                authorizedCompanyId,
                request.branchId(),
                request.provider(),
                request.sourceType(),
                request.sourceId(),
                request.amount(),
                request.currency(),
                request.idempotencyKey(),
                request.description(),
                request.returnUrl(),
                request.failureUrl(),
                request.customerName(),
                request.customerPhone(),
                context.getUserId()
        );
        return ResponseEntity.ok(orchestrationService.initiatePayment(command));
    }

    @GetMapping("/{internalRef}/status")
    public ResponseEntity<PaymentStatusResponse> getStatus(
            @PathVariable("internalRef") String internalRef,
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId", required = false) Long companyId) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long targetCompanyId = companyId != null ? companyId : context.getCompanyId();
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(targetCompanyId);
        return ResponseEntity.ok(
                orchestrationService.getStatus(effectiveTenantId, authorizedCompanyId, internalRef));
    }

    @PostMapping("/{internalRef}/recheck")
    public ResponseEntity<PaymentStatusResponse> recheck(
            @PathVariable("internalRef") String internalRef,
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId", required = false) Long companyId) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long targetCompanyId = companyId != null ? companyId : context.getCompanyId();
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(targetCompanyId);
        return ResponseEntity.ok(orchestrationService.recheckPayment(
                effectiveTenantId,
                authorizedCompanyId,
                internalRef,
                context.getUserId()));
    }

    @PostMapping("/{internalRef}/confirm-manual")
    public ResponseEntity<PaymentStatusResponse> confirmManual(
            @PathVariable("internalRef") String internalRef,
            @RequestParam(name = "tenantId", required = false) Long tenantId,
            @RequestParam(name = "companyId", required = false) Long companyId,
            @RequestBody Map<String, String> body) {
        Long effectiveTenantId = accessGuard.resolveTenantId(tenantId);
        Long targetCompanyId = companyId != null ? companyId : context.getCompanyId();
        Long authorizedCompanyId = accessGuard.requireAuthorizedCompanyId(targetCompanyId);
        return ResponseEntity.ok(orchestrationService.verifyWithProvider(
                effectiveTenantId,
                authorizedCompanyId,
                internalRef,
                body != null ? body : Map.of(),
                context.getUserId()));
    }
}
