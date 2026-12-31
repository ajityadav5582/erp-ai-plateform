package com.erpai.integration.payment.adapter.out.gateway.khalti;

import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.shared.payment.PaymentMode;
import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentQrMode;
import com.erp.platform.shared.payment.PaymentStatus;
import com.erpai.integration.ird.adapter.out.crypto.AesGcmCryptoAdapter;
import com.erpai.integration.payment.application.PaymentProviderStrategy;
import com.erpai.integration.payment.domain.PaymentTransaction;
import com.erpai.integration.payment.domain.TenantPaymentConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class KhaltiPaymentAdapter implements PaymentProviderStrategy {

    private static final String SANDBOX_INITIATE_URL = "https://dev.khalti.com/api/v2/epayment/initiate/";
    private static final String LIVE_INITIATE_URL = "https://khalti.com/api/v2/epayment/initiate/";
    private static final String SANDBOX_LOOKUP_URL = "https://dev.khalti.com/api/v2/epayment/lookup/";
    private static final String LIVE_LOOKUP_URL = "https://khalti.com/api/v2/epayment/lookup/";
    private static final long MIN_AMOUNT_PAISA = 1000L;
    private static final String DEFAULT_RETURN_URL = "https://erp.local/payments/khalti/callback";
    private static final String DEFAULT_WEBSITE_URL = "https://erp.local";

    private final RestClient restClient;
    private final AesGcmCryptoAdapter cryptoAdapter;
    private final ObjectMapper objectMapper;

    @Autowired
    public KhaltiPaymentAdapter(
            @Qualifier("paymentRestClient") RestClient restClient,
            AesGcmCryptoAdapter cryptoAdapter,
            ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.cryptoAdapter = cryptoAdapter;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    public KhaltiPaymentAdapter(RestClient restClient, AesGcmCryptoAdapter cryptoAdapter) {
        this(restClient, cryptoAdapter, new ObjectMapper());
    }

    @Override
    public PaymentProviderType providerType() {
        return PaymentProviderType.KHALTI;
    }

    @Override
    public void validateConfig(TenantPaymentConfig config) {
        if (config.getQrMode() == PaymentQrMode.STATIC_QR) {
            if (isBlank(config.getStaticQrPayload())) {
                throw new ValidationException("Khalti Static QR requires staticQrPayload");
            }
            return;
        }
        if (isBlank(config.getEncryptedSecretKey())) {
            throw new ValidationException("Khalti Secret Key is required");
        }
    }

    @Override
    public ProviderCallResult initiate(TenantPaymentConfig config, PaymentTransaction tx) {
        validateConfig(config);
        Instant expiresAt = Instant.now().plusSeconds(900);

        if (config.getQrMode() == PaymentQrMode.STATIC_QR) {
            return new ProviderCallResult(
                    PaymentStatus.PENDING,
                    tx.getInternalRef(),
                    config.getStaticQrPayload(),
                    null,
                    expiresAt,
                    "{\"mode\":\"STATIC_QR\"}",
                    "{\"status\":\"PENDING\"}"
            );
        }

        String secretKey = cryptoAdapter.decrypt(config.getEncryptedSecretKey());
        long amountPaisa = toPaisa(tx.getAmount());
        if (amountPaisa < MIN_AMOUNT_PAISA) {
            throw new ValidationException("Khalti requires a minimum amount of NPR 10.00 (1000 paisa)");
        }
        String initiateUrl = config.getMode() == PaymentMode.LIVE ? LIVE_INITIATE_URL : SANDBOX_INITIATE_URL;

        String returnUrl = extractJsonField(tx.getRawRequestSanitized(), "returnUrl", DEFAULT_RETURN_URL);
        String websiteUrl = extractJsonField(tx.getRawRequestSanitized(), "websiteUrl", deriveWebsiteOrigin(returnUrl));
        String orderName = extractJsonField(
                tx.getRawRequestSanitized(), "description", "ERP Payment " + tx.getInternalRef());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("return_url", returnUrl);
        body.put("website_url", websiteUrl);
        body.put("amount", amountPaisa);
        body.put("purchase_order_id", tx.getInternalRef());
        body.put("purchase_order_name", orderName);

        String rawResponse = restClient.post()
                .uri(initiateUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Key " + secretKey)
                .body(body)
                .retrieve()
                .body(String.class);

        try {
            JsonNode json = objectMapper.readTree(rawResponse);
            String pidx = json.path("pidx").asText();
            String paymentUrl = json.path("payment_url").asText();
            if (isBlank(pidx)) {
                throw new ConflictException("Khalti initiate response missing pidx");
            }
            String sanitizedReq = String.format(
                    "{\"amount_paisa\":%d,\"purchase_order_id\":\"%s\",\"mode\":\"%s\"}",
                    amountPaisa, tx.getInternalRef(), config.getMode());
            String sanitizedRes = String.format(
                    "{\"pidx\":\"%s\",\"payment_url\":\"%s\"}",
                    pidx, paymentUrl);

            return new ProviderCallResult(
                    PaymentStatus.PENDING,
                    pidx,
                    null,
                    paymentUrl,
                    expiresAt,
                    sanitizedReq,
                    sanitizedRes
            );
        } catch (ConflictException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ConflictException("Failed to initiate Khalti payment: " + ex.getMessage());
        }
    }

    @Override
    public ProviderCallResult verify(TenantPaymentConfig config, PaymentTransaction tx, Map<String, String> callbackParams) {
        validateConfig(config);

        if (config.getQrMode() == PaymentQrMode.STATIC_QR) {
            String ref = callbackParams.getOrDefault("transactionId", callbackParams.getOrDefault("reference", ""));
            if (isBlank(ref)) {
                throw new ValidationException("Manual reference ID is required for Khalti Static QR confirmation");
            }
            return new ProviderCallResult(
                    PaymentStatus.CONFIRMED, ref.trim(), config.getStaticQrPayload(), null, null, null,
                    "{\"mode\":\"STATIC_QR\",\"status\":\"Completed\"}");
        }

        String pidx = callbackParams != null ? callbackParams.get("pidx") : null;
        if (isBlank(pidx)) {
            pidx = tx.getProviderRef();
        }
        if (isBlank(pidx)) {
            throw new ValidationException("Khalti pidx is required for lookup verification");
        }

        String secretKey = cryptoAdapter.decrypt(config.getEncryptedSecretKey());
        String lookupUrl = config.getMode() == PaymentMode.LIVE ? LIVE_LOOKUP_URL : SANDBOX_LOOKUP_URL;

        String rawResponse = restClient.post()
                .uri(lookupUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Key " + secretKey)
                .body(Map.of("pidx", pidx))
                .retrieve()
                .body(String.class);

        try {
            JsonNode json = objectMapper.readTree(rawResponse);
            String remoteStatus = json.path("status").asText("");
            boolean refunded = json.path("refunded").asBoolean(false);
            long expectedPaisa = toPaisa(tx.getAmount());
            long verifiedPaisa = json.path("total_amount").asLong(-1L);

            if (verifiedPaisa != expectedPaisa) {
                throw new ConflictException(
                        "Khalti verified amount mismatch for " + tx.getInternalRef()
                                + ": expected " + expectedPaisa + " paisa, got " + verifiedPaisa + " paisa");
            }

            String txnId = json.path("transaction_id").asText(pidx);
            PaymentStatus mapped = mapKhaltiStatus(remoteStatus, refunded);
            String sanitizedRes = String.format(
                    "{\"pidx\":\"%s\",\"status\":\"%s\",\"refunded\":%s,\"total_amount\":%d,\"transaction_id\":\"%s\"}",
                    pidx, remoteStatus, refunded, verifiedPaisa, txnId);

            return new ProviderCallResult(mapped, txnId, null, null, null, null, sanitizedRes);
        } catch (ConflictException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ConflictException("Failed to verify Khalti payment: " + ex.getMessage());
        }
    }

    public static long toPaisa(BigDecimal amount) {
        return amount.multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    private static PaymentStatus mapKhaltiStatus(String status, boolean refunded) {
        if (refunded) {
            return PaymentStatus.FAILED;
        }
        if ("Completed".equalsIgnoreCase(status)) {
            return PaymentStatus.CONFIRMED;
        }
        if ("Pending".equalsIgnoreCase(status) || "Initiated".equalsIgnoreCase(status)) {
            return PaymentStatus.PENDING;
        }
        // Expired, User canceled, Refunded, Partially Refunded, or any unknown state are not paid.
        return PaymentStatus.FAILED;
    }

    private String extractJsonField(String rawJson, String fieldName, String fallback) {
        if (isBlank(rawJson)) {
            return fallback;
        }
        try {
            JsonNode node = objectMapper.readTree(rawJson).path(fieldName);
            String val = node.isTextual() ? node.asText() : null;
            return !isBlank(val) ? val.trim() : fallback;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static String deriveWebsiteOrigin(String url) {
        if (isBlank(url)) {
            return DEFAULT_WEBSITE_URL;
        }
        try {
            URI uri = URI.create(url.trim());
            if (uri.getScheme() != null && uri.getAuthority() != null) {
                return uri.getScheme() + "://" + uri.getAuthority();
            }
        } catch (Exception ignored) {
        }
        return DEFAULT_WEBSITE_URL;
    }

    private static boolean isBlank(String v) {
        return v == null || v.isBlank();
    }
}
