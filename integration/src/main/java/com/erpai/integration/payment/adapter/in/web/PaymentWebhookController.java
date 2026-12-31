package com.erpai.integration.payment.adapter.in.web;

import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentStatusResponse;
import com.erpai.integration.ird.adapter.out.crypto.AesGcmCryptoAdapter;
import com.erpai.integration.payment.adapter.out.gateway.esewa.EsewaSignatureHelper;
import com.erpai.integration.payment.adapter.out.gateway.fonepay.FonepayQrHelper;
import com.erpai.integration.payment.adapter.out.persistence.PaymentTransactionRepository;
import com.erpai.integration.payment.adapter.out.persistence.PaymentWebhookEventRepository;
import com.erpai.integration.payment.adapter.out.persistence.TenantPaymentConfigRepository;
import com.erpai.integration.payment.application.PaymentOrchestrationService;
import com.erpai.integration.payment.domain.PaymentTransaction;
import com.erpai.integration.payment.domain.PaymentWebhookEvent;
import com.erpai.integration.payment.domain.TenantPaymentConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1/integration/payments/webhooks")
@RequiredArgsConstructor
public class PaymentWebhookController {

    private final PaymentOrchestrationService orchestrationService;
    private final PaymentTransactionRepository transactionRepository;
    private final TenantPaymentConfigRepository configRepository;
    private final PaymentWebhookEventRepository webhookEventRepository;
    private final AesGcmCryptoAdapter cryptoAdapter;
    private final ObjectMapper objectMapper;

    @PostMapping("/{provider}")
    public ResponseEntity<Map<String, Object>> handlePostWebhook(
            @PathVariable("provider") String provider,
            @RequestParam Map<String, String> queryParams,
            @RequestHeader Map<String, String> headers,
            @RequestBody(required = false) String rawBody) {
        return processWebhook(provider, queryParams, headers, rawBody);
    }

    @GetMapping("/{provider}")
    public ResponseEntity<Map<String, Object>> handleGetWebhook(
            @PathVariable("provider") String provider,
            @RequestParam Map<String, String> queryParams,
            @RequestHeader Map<String, String> headers) {
        return processWebhook(provider, queryParams, headers, null);
    }

    @PostMapping("/{provider}/failed")
    public ResponseEntity<Map<String, Object>> handlePostFailedWebhook(
            @PathVariable("provider") String provider,
            @RequestParam Map<String, String> queryParams,
            @RequestHeader Map<String, String> headers,
            @RequestBody(required = false) String rawBody) {
        return processFailureWebhook(provider, queryParams, headers, rawBody);
    }

    @GetMapping("/{provider}/failed")
    public ResponseEntity<Map<String, Object>> handleGetFailedWebhook(
            @PathVariable("provider") String provider,
            @RequestParam Map<String, String> queryParams,
            @RequestHeader Map<String, String> headers) {
        return processFailureWebhook(provider, queryParams, headers, null);
    }

    private ResponseEntity<Map<String, Object>> processFailureWebhook(
            String rawProvider,
            Map<String, String> queryParams,
            Map<String, String> headers,
            String rawBody) {
        PaymentProviderType providerType = parseProvider(rawProvider);
        Map<String, String> params = mergeParams(providerType, queryParams, rawBody);
        boolean hasRef = params.containsKey("data")
                || params.containsKey("transaction_uuid")
                || params.containsKey("pidx")
                || params.containsKey("purchase_order_id")
                || params.containsKey("PRN")
                || params.containsKey("prn");
        if (hasRef) {
            return processWebhook(rawProvider, queryParams, headers, rawBody);
        }
        return ResponseEntity.ok(Map.of(
                "status", "FAILED",
                "provider", providerType.name(),
                "message", "Payment cancelled or failed at gateway"
        ));
    }

    private ResponseEntity<Map<String, Object>> processWebhook(
            String rawProvider,
            Map<String, String> queryParams,
            Map<String, String> headers,
            String rawBody) {
        PaymentProviderType providerType = parseProvider(rawProvider);
        Map<String, String> params = mergeParams(providerType, queryParams, rawBody);
        String eventId = firstNonBlank(
                params.get("event_id"),
                params.get("eventId"),
                headerIgnoreCase(headers, "x-event-id"));

        if (eventId != null) {
            Optional<PaymentWebhookEvent> existingEvent =
                    webhookEventRepository.findByProviderAndEventId(providerType, eventId);
            if (existingEvent.isPresent() && existingEvent.get().getProcessedAt() != null) {
                return ResponseEntity.ok(Map.of(
                        "status", "OK",
                        "duplicate", true,
                        "eventId", eventId
                ));
            }
        }

        PaymentTransaction tx = resolveTransaction(providerType, params);
        TenantPaymentConfig cfg = configRepository
                .resolveEffectiveConfig(tx.getTenantId(), tx.getCompanyId(), tx.getBranchId(), providerType)
                .orElse(null);

        boolean signatureValid = validateInboundSignatureIfPresent(providerType, cfg, tx, params);
        String payloadJson = buildPayloadJson(params);
        if (!signatureValid) {
            saveWebhookEventSafely(providerType, eventId, tx.getProviderRef(), false, payloadJson, null);
            throw new ConflictException("Invalid webhook signature for " + providerType + " / " + tx.getInternalRef());
        }

        // Server-to-server verification + exact amount check runs OUTSIDE any long DB write tx.
        PaymentStatusResponse status = orchestrationService.verifyWithProvider(
                tx.getTenantId(),
                tx.getCompanyId(),
                tx.getInternalRef(),
                params,
                "webhook:" + providerType.name());

        saveWebhookEventSafely(
                providerType,
                eventId,
                status.providerRef() != null ? status.providerRef() : tx.getProviderRef(),
                true,
                payloadJson,
                Instant.now());

        return ResponseEntity.ok(Map.of(
                "status", "OK",
                "duplicate", false,
                "internalRef", status.internalRef(),
                "paymentStatus", status.status().name()
        ));
    }

    private PaymentTransaction resolveTransaction(PaymentProviderType provider, Map<String, String> params) {
        String internalRef = firstNonBlank(
                params.get("transaction_uuid"),
                params.get("purchase_order_id"),
                params.get("PRN"),
                params.get("prn"),
                params.get("internalRef"),
                params.get("internal_ref"));
        if (internalRef != null) {
            Optional<PaymentTransaction> byInternal = transactionRepository.findByInternalRef(internalRef);
            if (byInternal.isPresent()) {
                return byInternal.get();
            }
        }

        String providerRef = firstNonBlank(
                params.get("pidx"),
                params.get("ref_id"),
                params.get("refId"),
                params.get("traceId"),
                params.get("transaction_id"),
                params.get("tidx"),
                params.get("providerRef"));
        if (providerRef != null) {
            Optional<PaymentTransaction> byProvider =
                    transactionRepository.findByProviderAndProviderRef(provider, providerRef);
            if (byProvider.isPresent()) {
                return byProvider.get();
            }
        }

        throw new ResourceNotFoundException(
                "Payment transaction for webhook",
                internalRef != null ? internalRef : String.valueOf(providerRef));
    }

    private boolean validateInboundSignatureIfPresent(
            PaymentProviderType provider,
            TenantPaymentConfig cfg,
            PaymentTransaction tx,
            Map<String, String> params) {
        if (cfg == null || cfg.getEncryptedSecretKey() == null || cfg.getEncryptedSecretKey().isBlank()) {
            return true;
        }
        String secret = cryptoAdapter.decrypt(cfg.getEncryptedSecretKey());

        if (provider == PaymentProviderType.ESEWA) {
            String sig = params.get("signature");
            String signedFields = params.get("signed_field_names");
            if (sig != null && !sig.isBlank() && signedFields != null && !signedFields.isBlank()) {
                return EsewaSignatureHelper.verifySignedFields(params, signedFields, sig, secret);
            }
        } else if (provider == PaymentProviderType.FONEPAY) {
            String sig = firstNonBlank(params.get("dataValidation"), params.get("dv"));
            if (sig != null) {
                String message = params.getOrDefault("prn", params.getOrDefault("PRN", tx.getInternalRef()))
                        + "," + params.getOrDefault("amount", FonepayQrHelper.formatAmount(tx.getAmount()))
                        + "," + params.getOrDefault("traceId", "");
                return FonepayQrHelper.verifyCallbackHmac(message, sig, secret);
            }
        }
        return true;
    }

    private void saveWebhookEventSafely(
            PaymentProviderType provider,
            String eventId,
            String providerRef,
            boolean signatureValid,
            String payloadJson,
            Instant processedAt) {
        try {
            PaymentWebhookEvent event = new PaymentWebhookEvent();
            event.setProvider(provider);
            event.setEventId(eventId);
            event.setProviderRef(providerRef);
            event.setSignatureValid(signatureValid);
            event.setPayloadJsonb(payloadJson);
            event.setProcessedAt(processedAt);
            webhookEventRepository.save(event);
        } catch (DataIntegrityViolationException ignored) {
            // Concurrent duplicate delivery with same (provider, event_id) already persisted.
        }
    }

    private Map<String, String> mergeParams(
            PaymentProviderType provider,
            Map<String, String> queryParams,
            String rawBody) {
        Map<String, String> merged = new LinkedHashMap<>();
        if (queryParams != null) {
            merged.putAll(queryParams);
        }
        if (rawBody != null && !rawBody.isBlank()) {
            String trimmed = rawBody.trim();
            if (trimmed.startsWith("{")) {
                try {
                    JsonNode node = objectMapper.readTree(trimmed);
                    node.fields().forEachRemaining(e -> merged.put(e.getKey(), e.getValue().asText("")));
                } catch (Exception ignored) {
                }
            } else if (trimmed.contains("=")) {
                for (String pair : trimmed.split("&")) {
                    int idx = pair.indexOf('=');
                    if (idx > 0) {
                        String k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                        String v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                        merged.put(k, v);
                    }
                }
            }
        }

        if (provider == PaymentProviderType.ESEWA) {
            String encodedData = merged.get("data");
            if (encodedData != null && !encodedData.isBlank()) {
                try {
                    byte[] decoded = Base64.getDecoder().decode(encodedData.trim());
                    JsonNode dataJson = objectMapper.readTree(new String(decoded, StandardCharsets.UTF_8));
                    dataJson.fields().forEachRemaining(e -> merged.put(e.getKey(), e.getValue().asText("")));
                } catch (Exception ignored) {
                }
            }
        }
        return merged;
    }

    private String buildPayloadJson(Map<String, String> params) {
        try {
            return objectMapper.writeValueAsString(params);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private static PaymentProviderType parseProvider(String rawProvider) {
        if (rawProvider == null || rawProvider.isBlank()) {
            throw new ValidationException("Payment provider is required");
        }
        String normalized = rawProvider.trim().toUpperCase().replace('-', '_');
        try {
            return PaymentProviderType.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Unsupported payment provider: " + rawProvider);
        }
    }

    private static String headerIgnoreCase(Map<String, String> headers, String target) {
        if (headers == null) {
            return null;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (target.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }
}
