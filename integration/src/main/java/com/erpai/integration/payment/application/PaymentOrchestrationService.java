package com.erpai.integration.payment.application;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.exception.ForbiddenException;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.shared.payment.*;
import com.erpai.integration.ird.config.IntegrationAccessGuard;
import com.erpai.integration.payment.adapter.out.gateway.esewa.EsewaPaymentAdapter;
import com.erpai.integration.payment.adapter.out.persistence.PaymentTransactionRepository;
import com.erpai.integration.payment.adapter.out.persistence.TenantPaymentConfigRepository;
import com.erpai.integration.payment.domain.PaymentTransaction;
import com.erpai.integration.payment.domain.TenantPaymentConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Central orchestrator for payment initiation, idempotent deduplication, state transitions,
 * and branch-aware provider discovery. External gateway calls execute outside DB write transactions.
 */
@Service
public class PaymentOrchestrationService implements PaymentGatewayPort {

    private static final long EXPIRY_GRACE_SECONDS = 120L;
    private static final Set<PaymentStatus> TERMINAL_STATUSES = EnumSet.of(
            PaymentStatus.CONFIRMED,
            PaymentStatus.FAILED,
            PaymentStatus.EXPIRED,
            PaymentStatus.CANCELLED,
            PaymentStatus.REFUNDED
    );

    private final PaymentTransactionRepository transactionRepository;
    private final TenantPaymentConfigRepository configRepository;
    private final Map<PaymentProviderType, PaymentProviderStrategy> strategies;
    private final ApplicationEventPublisher eventPublisher;

    private TransactionTemplate txTemplate;
    private IntegrationAccessGuard accessGuard;
    private BusinessContextAccessor businessContextAccessor;

    public PaymentOrchestrationService(
            PaymentTransactionRepository transactionRepository,
            TenantPaymentConfigRepository configRepository,
            List<PaymentProviderStrategy> strategyList,
            ApplicationEventPublisher eventPublisher) {
        this.transactionRepository = transactionRepository;
        this.configRepository = configRepository;
        this.strategies = strategyList == null
                ? Map.of()
                : strategyList.stream().collect(Collectors.toMap(
                        PaymentProviderStrategy::providerType,
                        Function.identity(),
                        (a, b) -> a));
        this.eventPublisher = eventPublisher;
    }

    @Autowired(required = false)
    public void setTransactionManager(PlatformTransactionManager transactionManager) {
        if (transactionManager != null) {
            TransactionTemplate tpl = new TransactionTemplate(transactionManager);
            tpl.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            this.txTemplate = tpl;
        }
    }

    @Autowired(required = false)
    public void setAccessGuard(IntegrationAccessGuard accessGuard) {
        this.accessGuard = accessGuard;
    }

    @Autowired(required = false)
    public void setBusinessContextAccessor(BusinessContextAccessor businessContextAccessor) {
        this.businessContextAccessor = businessContextAccessor;
    }

    @Override
    public PaymentIntentResponse initiatePayment(PaymentIntentRequest request) {
        validateInitiateRequest(request);

        Optional<PaymentTransaction> existingOpt = transactionRepository.findByIdempotencyKey(request.idempotencyKey().trim());
        if (existingOpt.isPresent()) {
            PaymentTransaction existing = existingOpt.get();
            assertSameScope(existing, request.tenantId(), request.companyId());
            TenantPaymentConfig cfg = configRepository
                    .resolveEffectiveConfig(existing.getTenantId(), existing.getCompanyId(), existing.getBranchId(), existing.getProvider())
                    .orElse(null);
            return toIntentResponse(existing, cfg);
        }

        TenantPaymentConfig config = configRepository
                .resolveEffectiveConfig(request.tenantId(), request.companyId(), request.branchId(), request.provider())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Payment configuration for provider " + request.provider(), request.companyId()));

        if (!config.isEnabled() && request.sourceType() != PaymentSourceType.ADMIN_SMOKE_TEST) {
            throw new ConflictException("Payment provider " + request.provider() + " is currently disabled");
        }

        CreateDraftOutcome draftOutcome;
        try {
            draftOutcome = inTransaction(() -> {
                Optional<PaymentTransaction> doubleCheck = transactionRepository.findByIdempotencyKey(request.idempotencyKey().trim());
                if (doubleCheck.isPresent()) {
                    PaymentTransaction existing = doubleCheck.get();
                    assertSameScope(existing, request.tenantId(), request.companyId());
                    return new CreateDraftOutcome(existing, true);
                }

                PaymentTransaction tx = new PaymentTransaction();
                tx.setTenantId(request.tenantId());
                tx.setCompanyId(request.companyId());
                tx.setBranchId(request.branchId());
                tx.setIdempotencyKey(request.idempotencyKey().trim());
                tx.setProvider(request.provider());
                tx.setSourceType(request.sourceType() != null ? request.sourceType() : PaymentSourceType.POS_ORDER);
                tx.setSourceId(request.sourceId());
                tx.setInternalRef(generateInternalRef());
                tx.setAmount(request.amount().setScale(2, RoundingMode.HALF_UP));
                tx.setCurrency(request.resolvedCurrency());
                tx.setStatus(PaymentStatus.INITIATED);
                tx.setRawRequestSanitized(buildSanitizedRequestJson(request));
                tx.setCreatedBy(resolveActor(request.initiatedBy()));
                tx.setUpdatedBy(resolveActor(request.initiatedBy()));
                return new CreateDraftOutcome(transactionRepository.save(tx), false);
            });
        } catch (DataIntegrityViolationException ex) {
            PaymentTransaction winner = transactionRepository.findByIdempotencyKey(request.idempotencyKey().trim())
                    .orElseThrow(() -> ex);
            assertSameScope(winner, request.tenantId(), request.companyId());
            return toIntentResponse(winner, config);
        }

        PaymentTransaction tx = draftOutcome.tx();
        if (draftOutcome.reused()) {
            return toIntentResponse(tx, config);
        }

        // External gateway call runs strictly OUTSIDE any open DB write transaction.
        PaymentProviderStrategy.ProviderCallResult callResult = invokeStrategyInitiate(config, tx);

        PaymentTransaction updated = inTransaction(() -> {
            PaymentTransaction fresh = transactionRepository.findById(tx.getId()).orElse(tx);
            applyCallResult(fresh, callResult);
            fresh.setUpdatedBy(resolveActor(request.initiatedBy()));
            PaymentTransaction saved = transactionRepository.save(fresh);
            if (saved.getStatus() == PaymentStatus.CONFIRMED) {
                publishVerifiedEvent(saved, config);
            }
            return saved;
        });

        return toIntentResponse(updated, config, callResult != null ? callResult.formFields() : null);
    }

    /**
     * Verifies a transaction with its provider strategy outside any open DB write transaction,
     * then transitions state and publishes {@link PaymentVerifiedEvent} on confirmation.
     */
    public PaymentStatusResponse verifyWithProvider(
            Long tenantId,
            Long companyId,
            String internalRef,
            Map<String, String> callbackParams,
            String actor) {
        PaymentTransaction tx = transactionRepository
                .findByTenantIdAndCompanyIdAndInternalRef(tenantId, companyId, internalRef)
                .orElseThrow(() -> new ResourceNotFoundException("Payment transaction", internalRef));

        TenantPaymentConfig cfg = configRepository
                .resolveEffectiveConfig(tenantId, companyId, tx.getBranchId(), tx.getProvider())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Payment configuration for provider " + tx.getProvider(), companyId));

        if (tx.getStatus() == PaymentStatus.CONFIRMED) {
            return toStatusResponse(tx, cfg);
        }

        PaymentProviderStrategy strategy = strategies.get(tx.getProvider());
        if (strategy == null) {
            throw new ConflictException("No payment strategy registered for provider " + tx.getProvider());
        }

        PaymentProviderStrategy.ProviderCallResult result = strategy.verify(
                cfg, tx, callbackParams != null ? callbackParams : Map.of());

        return inTransaction(() -> {
            PaymentTransaction fresh = transactionRepository
                    .findByTenantIdAndCompanyIdAndInternalRef(tenantId, companyId, internalRef)
                    .orElse(tx);
            PaymentStatus prev = fresh.getStatus();
            if (prev == PaymentStatus.CONFIRMED) {
                return toStatusResponse(fresh, cfg);
            }
            applyCallResult(fresh, result);
            fresh.setUpdatedBy(resolveActor(actor));
            PaymentTransaction saved = transactionRepository.save(fresh);
            if (saved.getStatus() == PaymentStatus.CONFIRMED) {
                publishVerifiedEvent(saved, cfg);
            }
            return toStatusResponse(saved, cfg);
        });
    }

    /**
     * Scoped convenience entry point for on-demand recheck using active tenant/company guards.
     */
    public PaymentStatusResponse recheckPayment(String internalRef) {
        if (accessGuard == null || businessContextAccessor == null) {
            throw new ForbiddenException("Tenant and company guard context is required for recheckPayment");
        }
        Long tenantId = accessGuard.resolveTenantId(null);
        Long companyId = accessGuard.requireAuthorizedCompanyId(businessContextAccessor.getCompanyId());
        return recheckPayment(tenantId, companyId, internalRef, businessContextAccessor.getUserId());
    }

    /**
     * Performs race-condition-safe on-demand verification against the gateway (outside DB write locks)
     * and transitions pending/initiated intents via atomic conditional SQL.
     */
    public PaymentStatusResponse recheckPayment(
            Long tenantId,
            Long companyId,
            String internalRef,
            String actor) {
        if (internalRef == null || internalRef.isBlank()) {
            throw new ValidationException("internalRef is required");
        }
        PaymentTransaction tx = transactionRepository
                .findByTenantIdAndCompanyIdAndInternalRef(tenantId, companyId, internalRef.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Payment transaction", internalRef));

        TenantPaymentConfig cfg = configRepository
                .resolveEffectiveConfig(tenantId, companyId, tx.getBranchId(), tx.getProvider())
                .orElse(null);

        if (isTerminalStatus(tx.getStatus())) {
            return toStatusResponse(tx, cfg);
        }

        Instant now = Instant.now();
        if (tx.getProvider() == PaymentProviderType.BANK_TRANSFER
                || (cfg != null && cfg.getQrMode() == PaymentQrMode.STATIC_QR)) {
            if (isExpiredWithGrace(tx, now)) {
                return applyAtomicTransition(
                        tenantId, companyId, tx, cfg,
                        PaymentStatus.EXPIRED, null, tx.getProviderRef(),
                        "{\"reason\":\"EXPIRED_PAST_GRACE_WINDOW\"}");
            }
            return toStatusResponse(tx, cfg);
        }

        if (cfg == null) {
            throw new ResourceNotFoundException(
                    "Payment configuration for provider " + tx.getProvider(), companyId);
        }

        PaymentProviderStrategy strategy = strategies.get(tx.getProvider());
        if (strategy == null) {
            throw new ConflictException("No payment strategy registered for provider " + tx.getProvider());
        }

        PaymentProviderStrategy.ProviderCallResult result;
        try {
            result = strategy.verify(cfg, tx, Map.of());
        } catch (ConflictException ex) {
            String discrepancyJson = String.format(
                    "{\"error\":\"VERIFICATION_CONFLICT\",\"message\":\"%s\"}",
                    escapeJson(ex.getMessage()));
            inTransaction(() -> {
                transactionRepository.transitionPendingTransaction(
                        tx.getId(), tx.getStatus().name(), null, tx.getProviderRef(), discrepancyJson);
                if (!isTerminalStatus(tx.getStatus())) {
                    tx.setRawResponseSanitized(discrepancyJson);
                }
                return null;
            });
            throw ex;
        }

        PaymentStatus remoteStatus = result != null && result.status() != null
                ? result.status()
                : PaymentStatus.PENDING;
        String providerRef = result != null ? result.providerRef() : tx.getProviderRef();
        String sanitizedResponse = result != null ? result.sanitizedResponse() : null;

        if (remoteStatus == PaymentStatus.CONFIRMED) {
            return applyAtomicTransition(
                    tenantId, companyId, tx, cfg,
                    PaymentStatus.CONFIRMED, Instant.now(), providerRef, sanitizedResponse);
        }

        if (remoteStatus == PaymentStatus.FAILED) {
            return applyAtomicTransition(
                    tenantId, companyId, tx, cfg,
                    PaymentStatus.FAILED, null, providerRef, sanitizedResponse);
        }

        if (isExpiredWithGrace(tx, Instant.now())) {
            String expiredPayload = sanitizedResponse != null
                    ? sanitizedResponse
                    : "{\"reason\":\"EXPIRED_PAST_GRACE_WINDOW\"}";
            return applyAtomicTransition(
                    tenantId, companyId, tx, cfg,
                    PaymentStatus.EXPIRED, null, providerRef, expiredPayload);
        }

        if (tx.getStatus() == PaymentStatus.INITIATED || sanitizedResponse != null || providerRef != null) {
            return applyAtomicTransition(
                    tenantId, companyId, tx, cfg,
                    PaymentStatus.PENDING, null, providerRef, sanitizedResponse);
        }

        return toStatusResponse(tx, cfg);
    }

    /**
     * Atomically transitions a non-terminal intent to {@link PaymentStatus#EXPIRED} if it has
     * exceeded {@code expires_at + 120s} grace window. Used when gateway polling errors after expiry.
     */
    public PaymentStatusResponse expireIfPastGrace(Long tenantId, Long companyId, String internalRef) {
        PaymentTransaction tx = transactionRepository
                .findByTenantIdAndCompanyIdAndInternalRef(tenantId, companyId, internalRef)
                .orElseThrow(() -> new ResourceNotFoundException("Payment transaction", internalRef));
        TenantPaymentConfig cfg = configRepository
                .resolveEffectiveConfig(tenantId, companyId, tx.getBranchId(), tx.getProvider())
                .orElse(null);
        if (isTerminalStatus(tx.getStatus()) || !isExpiredWithGrace(tx, Instant.now())) {
            return toStatusResponse(tx, cfg);
        }
        return applyAtomicTransition(
                tenantId, companyId, tx, cfg,
                PaymentStatus.EXPIRED, null, tx.getProviderRef(),
                "{\"reason\":\"EXPIRED_PAST_GRACE_WINDOW\"}");
    }

    /**
     * Transitions an existing payment transaction using strict state-machine rules and publishes
     * {@link PaymentVerifiedEvent} when transitioning to {@link PaymentStatus#CONFIRMED}.
     */
    @Transactional
    public PaymentStatusResponse transitionStatus(
            Long tenantId,
            Long companyId,
            String internalRef,
            PaymentStatus targetStatus,
            String providerRef,
            String sanitizedResponse,
            String actor) {
        PaymentTransaction tx = transactionRepository
                .findByTenantIdAndCompanyIdAndInternalRef(tenantId, companyId, internalRef)
                .orElseThrow(() -> new ResourceNotFoundException("Payment transaction", internalRef));

        PaymentStatus previousStatus = tx.getStatus();
        tx.transitionTo(targetStatus, providerRef, sanitizedResponse, Instant.now());
        tx.setUpdatedBy(resolveActor(actor));
        PaymentTransaction saved = transactionRepository.save(tx);

        TenantPaymentConfig cfg = configRepository
                .resolveEffectiveConfig(tenantId, companyId, saved.getBranchId(), saved.getProvider())
                .orElse(null);

        if (previousStatus != PaymentStatus.CONFIRMED && saved.getStatus() == PaymentStatus.CONFIRMED) {
            publishVerifiedEvent(saved, cfg);
        }

        return toStatusResponse(saved, cfg);
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentStatusResponse getStatus(Long tenantId, Long companyId, String internalRef) {
        PaymentTransaction tx = transactionRepository
                .findByTenantIdAndCompanyIdAndInternalRef(tenantId, companyId, internalRef)
                .orElseThrow(() -> new ResourceNotFoundException("Payment transaction", internalRef));
        TenantPaymentConfig cfg = configRepository
                .resolveEffectiveConfig(tenantId, companyId, tx.getBranchId(), tx.getProvider())
                .orElse(null);
        return toStatusResponse(tx, cfg);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EnabledPaymentProviderSummary> getEnabledProvidersForBranch(
            Long tenantId, Long companyId, Long branchId) {
        List<TenantPaymentConfig> all = configRepository
                .findByTenantIdAndCompanyIdOrderByBranchIdAscProviderAsc(tenantId, companyId);

        Map<PaymentProviderType, TenantPaymentConfig> resolved = new EnumMap<>(PaymentProviderType.class);
        for (TenantPaymentConfig cfg : all) {
            if (cfg.getBranchId() == null) {
                resolved.put(cfg.getProvider(), cfg);
            }
        }
        if (branchId != null) {
            for (TenantPaymentConfig cfg : all) {
                if (branchId.equals(cfg.getBranchId())) {
                    resolved.put(cfg.getProvider(), cfg);
                }
            }
        }

        return resolved.values().stream()
                .filter(TenantPaymentConfig::isEnabled)
                .map(cfg -> new EnabledPaymentProviderSummary(
                        cfg.getProvider(),
                        cfg.getMode(),
                        cfg.getQrMode(),
                        cfg.getBankAccountName(),
                        cfg.getBankAccountNumber(),
                        cfg.getBankName(),
                        cfg.getStaticQrPayload(),
                        cfg.getClearingAccountId()))
                .toList();
    }

    private PaymentStatusResponse applyAtomicTransition(
            Long tenantId,
            Long companyId,
            PaymentTransaction tx,
            TenantPaymentConfig cfg,
            PaymentStatus targetStatus,
            Instant verifiedAt,
            String providerRef,
            String sanitizedResponse) {
        return inTransaction(() -> {
            int rowsUpdated = transactionRepository.transitionPendingTransaction(
                    tx.getId(),
                    targetStatus.name(),
                    verifiedAt,
                    providerRef,
                    sanitizedResponse
            );
            PaymentTransaction latest = transactionRepository
                    .findByTenantIdAndCompanyIdAndInternalRef(tenantId, companyId, tx.getInternalRef())
                    .orElse(tx);

            if (rowsUpdated == 1) {
                if (latest.getStatus() != targetStatus) {
                    latest.setStatus(targetStatus);
                    if (verifiedAt != null) {
                        latest.setVerifiedAt(verifiedAt);
                    }
                    if (providerRef != null && !providerRef.isBlank()) {
                        latest.setProviderRef(providerRef);
                    }
                    if (sanitizedResponse != null) {
                        latest.setRawResponseSanitized(sanitizedResponse);
                    }
                }
                if (targetStatus == PaymentStatus.CONFIRMED) {
                    publishVerifiedEvent(latest, cfg);
                }
            }
            return toStatusResponse(latest, cfg);
        });
    }

    private static boolean isTerminalStatus(PaymentStatus status) {
        return status != null && TERMINAL_STATUSES.contains(status);
    }

    private static boolean isExpiredWithGrace(PaymentTransaction tx, Instant now) {
        return tx.getExpiresAt() != null
                && now.isAfter(tx.getExpiresAt().plusSeconds(EXPIRY_GRACE_SECONDS));
    }

    private static String escapeJson(String input) {
        if (input == null) {
            return "";
        }
        return input
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", " ")
                .replace("\n", " ");
    }

    private PaymentProviderStrategy.ProviderCallResult invokeStrategyInitiate(
            TenantPaymentConfig config, PaymentTransaction tx) {
        PaymentProviderStrategy strategy = strategies.get(config.getProvider());
        if (strategy != null) {
            return strategy.initiate(config, tx);
        }
        if (tx.getSourceType() == PaymentSourceType.ADMIN_SMOKE_TEST
                || config.getProvider() == PaymentProviderType.BANK_TRANSFER
                || config.getQrMode() == PaymentQrMode.STATIC_QR) {
            return new PaymentProviderStrategy.ProviderCallResult(
                    PaymentStatus.PENDING,
                    tx.getInternalRef(),
                    config.getStaticQrPayload(),
                    null,
                    Instant.now().plusSeconds(900),
                    tx.getRawRequestSanitized(),
                    "{\"mode\":\"UNWIRED_STUB\",\"status\":\"PENDING\"}"
            );
        }
        throw new ConflictException("No payment strategy registered for provider " + config.getProvider());
    }

    private static void applyCallResult(PaymentTransaction tx, PaymentProviderStrategy.ProviderCallResult result) {
        if (result == null) {
            return;
        }
        PaymentStatus nextStatus = result.status() != null ? result.status() : PaymentStatus.PENDING;
        tx.transitionTo(nextStatus, result.providerRef(), result.sanitizedResponse(), Instant.now());
        if (result.qrPayload() != null) {
            tx.setQrPayload(result.qrPayload());
        }
        if (result.redirectUrl() != null) {
            tx.setRedirectUrl(result.redirectUrl());
        }
        if (result.expiresAt() != null) {
            tx.setExpiresAt(result.expiresAt());
        }
        if (result.sanitizedRequest() != null) {
            tx.setRawRequestSanitized(result.sanitizedRequest());
        }
    }

    private void publishVerifiedEvent(PaymentTransaction tx, TenantPaymentConfig cfg) {
        if (eventPublisher == null) {
            return;
        }
        eventPublisher.publishEvent(new PaymentVerifiedEvent(
                tx.getId(),
                tx.getTenantId(),
                tx.getCompanyId(),
                tx.getBranchId(),
                tx.getProvider(),
                tx.getSourceType(),
                tx.getSourceId(),
                tx.getInternalRef(),
                tx.getProviderRef(),
                tx.getAmount(),
                tx.getCurrency(),
                cfg != null ? cfg.getClearingAccountId() : null,
                tx.getVerifiedAt()
        ));
    }

    private <T> T inTransaction(Supplier<T> work) {
        if (txTemplate != null) {
            return txTemplate.execute(status -> work.get());
        }
        return work.get();
    }

    private static void validateInitiateRequest(PaymentIntentRequest request) {
        if (request == null) {
            throw new ValidationException("Payment initiation request is required");
        }
        if (request.tenantId() == null || request.companyId() == null) {
            throw new ValidationException("tenantId and companyId are required");
        }
        if (request.provider() == null) {
            throw new ValidationException("Payment provider is required");
        }
        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("Payment amount must be greater than zero");
        }
        if (request.idempotencyKey() == null || request.idempotencyKey().isBlank()) {
            throw new ValidationException("idempotencyKey is required");
        }
    }

    private static void assertSameScope(PaymentTransaction existing, Long tenantId, Long companyId) {
        if (!Objects.equals(existing.getTenantId(), tenantId)
                || !Objects.equals(existing.getCompanyId(), companyId)) {
            throw new ConflictException("Idempotency key belongs to another tenant or company");
        }
    }

    private PaymentIntentResponse toIntentResponse(PaymentTransaction tx, TenantPaymentConfig cfg) {
        return toIntentResponse(tx, cfg, null);
    }

    private PaymentIntentResponse toIntentResponse(
            PaymentTransaction tx,
            TenantPaymentConfig cfg,
            Map<String, String> explicitFormFields) {
        Map<String, String> resolvedFormFields = explicitFormFields;
        if (resolvedFormFields == null
                && tx.getProvider() == PaymentProviderType.ESEWA
                && cfg != null
                && cfg.getQrMode() != PaymentQrMode.STATIC_QR
                && strategies.get(PaymentProviderType.ESEWA) instanceof EsewaPaymentAdapter esewa) {
            resolvedFormFields = esewa.buildFormFields(cfg, tx);
        }
        return new PaymentIntentResponse(
                tx.getId(),
                tx.getInternalRef(),
                tx.getProviderRef(),
                tx.getProvider(),
                cfg != null ? cfg.getMode() : PaymentMode.SANDBOX,
                cfg != null ? cfg.getQrMode() : PaymentQrMode.DYNAMIC_API,
                tx.getStatus(),
                tx.getAmount(),
                tx.getCurrency(),
                tx.getQrPayload(),
                tx.getRedirectUrl(),
                cfg != null ? cfg.getBankAccountName() : null,
                cfg != null ? cfg.getBankAccountNumber() : null,
                cfg != null ? cfg.getBankName() : null,
                cfg != null ? cfg.getClearingAccountId() : null,
                tx.getExpiresAt(),
                resolvedFormFields
        );
    }

    private static PaymentStatusResponse toStatusResponse(PaymentTransaction tx, TenantPaymentConfig cfg) {
        return new PaymentStatusResponse(
                tx.getId(),
                tx.getInternalRef(),
                tx.getProviderRef(),
                tx.getProvider(),
                tx.getSourceType(),
                tx.getSourceId(),
                tx.getStatus(),
                tx.getAmount(),
                tx.getCurrency(),
                cfg != null ? cfg.getClearingAccountId() : null,
                tx.getVerifiedAt(),
                tx.getExpiresAt()
        );
    }

    private static String generateInternalRef() {
        return "PAY-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
    }

    private static String buildSanitizedRequestJson(PaymentIntentRequest request) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                "{\"provider\":\"%s\",\"sourceType\":\"%s\",\"amount\":\"%s\",\"currency\":\"%s\"",
                request.provider().name(),
                request.sourceType() != null ? request.sourceType().name() : "POS_ORDER",
                request.amount().toPlainString(),
                request.resolvedCurrency()));
        if (request.returnUrl() != null && !request.returnUrl().isBlank()) {
            sb.append(",\"returnUrl\":\"").append(escapeJson(request.returnUrl().trim())).append('"');
        }
        if (request.failureUrl() != null && !request.failureUrl().isBlank()) {
            sb.append(",\"failureUrl\":\"").append(escapeJson(request.failureUrl().trim())).append('"');
        }
        if (request.description() != null && !request.description().isBlank()) {
            sb.append(",\"description\":\"").append(escapeJson(request.description().trim())).append('"');
        }
        sb.append('}');
        return sb.toString();
    }

    private static String resolveActor(String actor) {
        return (actor == null || actor.isBlank()) ? "system" : actor;
    }

    private record CreateDraftOutcome(PaymentTransaction tx, boolean reused) {
    }
}

