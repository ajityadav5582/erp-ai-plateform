package com.erpai.integration.payment.adapter.out.gateway.fonepay;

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
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class FonepayPaymentAdapter implements PaymentProviderStrategy {

    private static final String SANDBOX_QR_URL =
            "https://dev-clientapi.fonepay.com/api/merchant/merchantDetailsForThirdParty/thirdPartyDynamicQrDownload";
    private static final String LIVE_QR_URL =
            "https://clientapi.fonepay.com/api/merchant/merchantDetailsForThirdParty/thirdPartyDynamicQrDownload";
    private static final String SANDBOX_STATUS_URL =
            "https://dev-clientapi.fonepay.com/api/merchant/merchantDetailsForThirdParty/thirdPartyDynamicQrGetStatus";
    private static final String LIVE_STATUS_URL =
            "https://clientapi.fonepay.com/api/merchant/merchantDetailsForThirdParty/thirdPartyDynamicQrGetStatus";

    private static final long DYNAMIC_QR_TTL_SECONDS = 300L; // 5 minutes

    private final RestClient restClient;
    private final AesGcmCryptoAdapter cryptoAdapter;
    private final ObjectMapper objectMapper;

    @Autowired
    public FonepayPaymentAdapter(
            @Qualifier("paymentRestClient") RestClient restClient,
            AesGcmCryptoAdapter cryptoAdapter,
            ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.cryptoAdapter = cryptoAdapter;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    public FonepayPaymentAdapter(RestClient restClient, AesGcmCryptoAdapter cryptoAdapter) {
        this(restClient, cryptoAdapter, new ObjectMapper());
    }

    @Override
    public PaymentProviderType providerType() {
        return PaymentProviderType.FONEPAY;
    }

    @Override
    public void validateConfig(TenantPaymentConfig config) {
        if (config.getQrMode() == PaymentQrMode.STATIC_QR) {
            if (isBlank(config.getStaticQrPayload())) {
                throw new ValidationException("Fonepay Static QR requires staticQrPayload");
            }
            return;
        }
        if (isBlank(config.getMerchantCode())) {
            throw new ValidationException("Fonepay Merchant ID (merchantCode) is required");
        }
        if (isBlank(config.getApiUsername())) {
            throw new ValidationException("Fonepay API Username is required");
        }
        if (isBlank(config.getEncryptedSecretKey())) {
            throw new ValidationException("Fonepay Secret Key is required");
        }
    }

    @Override
    public ProviderCallResult initiate(TenantPaymentConfig config, PaymentTransaction tx) {
        validateConfig(config);

        if (config.getQrMode() == PaymentQrMode.STATIC_QR) {
            return new ProviderCallResult(
                    PaymentStatus.PENDING,
                    tx.getInternalRef(),
                    config.getStaticQrPayload(),
                    null,
                    Instant.now().plusSeconds(900),
                    "{\"qrMode\":\"STATIC_QR\"}",
                    "{\"status\":\"PENDING\"}"
            );
        }

        String secretKey = cryptoAdapter.decrypt(config.getEncryptedSecretKey());
        String formattedAmount = FonepayQrHelper.formatAmount(tx.getAmount());
        String remarks1 = "ERP";
        String remarks2 = tx.getInternalRef();
        String signature = FonepayQrHelper.signDynamicQr(
                tx.getAmount(), tx.getInternalRef(), config.getMerchantCode(), remarks1, remarks2, secretKey);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", formattedAmount);
        body.put("prn", tx.getInternalRef());
        body.put("merchantCode", config.getMerchantCode());
        if (!isBlank(config.getTerminalId())) {
            body.put("terminalId", config.getTerminalId());
        }
        body.put("username", config.getApiUsername());
        body.put("remarks1", remarks1);
        body.put("remarks2", remarks2);
        body.put("dataValidation", signature);

        String qrUrl = config.getMode() == PaymentMode.LIVE ? LIVE_QR_URL : SANDBOX_QR_URL;
        String rawResponse = restClient.post()
                .uri(qrUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);

        try {
            JsonNode json = objectMapper.readTree(rawResponse);
            String qrPayload = firstNonBlank(
                    json.path("qrMessage").asText(null),
                    json.path("qrPayload").asText(null),
                    json.path("qr").asText(null));
            if (isBlank(qrPayload)) {
                throw new ConflictException("Fonepay Dynamic QR response missing raw qrMessage payload");
            }
            String wsId = firstNonBlank(
                    json.path("qrId").asText(null),
                    json.path("thirdpartyQrWebSocketUrl").asText(null),
                    tx.getInternalRef());

            Instant expiresAt = Instant.now().plusSeconds(DYNAMIC_QR_TTL_SECONDS);
            String sanitizedReq = String.format(
                    "{\"qrMode\":\"DYNAMIC_API\",\"prn\":\"%s\",\"amount\":\"%s\",\"merchantCode\":\"%s\"}",
                    tx.getInternalRef(), formattedAmount, config.getMerchantCode());
            String sanitizedRes = String.format(
                    "{\"status\":\"PENDING\",\"prn\":\"%s\",\"expiresInSeconds\":%d}",
                    tx.getInternalRef(), DYNAMIC_QR_TTL_SECONDS);

            return new ProviderCallResult(
                    PaymentStatus.PENDING,
                    wsId,
                    qrPayload,
                    null,
                    expiresAt,
                    sanitizedReq,
                    sanitizedRes
            );
        } catch (ConflictException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ConflictException("Failed to generate Fonepay Dynamic QR: " + ex.getMessage());
        }
    }

    @Override
    public ProviderCallResult verify(TenantPaymentConfig config, PaymentTransaction tx, Map<String, String> callbackParams) {
        validateConfig(config);

        if (config.getQrMode() == PaymentQrMode.STATIC_QR) {
            String ref = firstNonBlank(
                    callbackParams.get("reference"),
                    callbackParams.get("traceId"),
                    callbackParams.get("providerRef"));
            if (isBlank(ref)) {
                throw new ValidationException("Trace/Reference ID is required for Fonepay Static QR confirmation");
            }
            validateOptionalAmount(tx, callbackParams.get("amount"), "Fonepay Static QR");
            return new ProviderCallResult(
                    PaymentStatus.CONFIRMED,
                    ref.trim(),
                    config.getStaticQrPayload(),
                    null,
                    null,
                    null,
                    String.format("{\"qrMode\":\"STATIC_QR\",\"reference\":\"%s\",\"status\":\"CONFIRMED\"}", ref.trim())
            );
        }

        String secretKey = cryptoAdapter.decrypt(config.getEncryptedSecretKey());

        // Optional callback HMAC verification when signature/dv is present in callback params
        String callbackSig = firstNonBlank(callbackParams.get("dataValidation"), callbackParams.get("dv"));
        if (!isBlank(callbackSig)) {
            String signedPayload = callbackParams.getOrDefault("prn", tx.getInternalRef())
                    + "," + callbackParams.getOrDefault("amount", FonepayQrHelper.formatAmount(tx.getAmount()))
                    + "," + callbackParams.getOrDefault("traceId", "");
            if (!FonepayQrHelper.verifyCallbackHmac(signedPayload, callbackSig, secretKey)) {
                throw new ConflictException("Fonepay callback HMAC verification failed for " + tx.getInternalRef());
            }
        }

        String statusUrl = config.getMode() == PaymentMode.LIVE ? LIVE_STATUS_URL : SANDBOX_STATUS_URL;
        String dv = FonepayQrHelper.signDynamicQr(
                tx.getAmount(), tx.getInternalRef(), config.getMerchantCode(), "", "", secretKey);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("prn", tx.getInternalRef());
        body.put("merchantCode", config.getMerchantCode());
        body.put("username", config.getApiUsername());
        body.put("dataValidation", dv);

        String rawResponse = restClient.post()
                .uri(statusUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);

        try {
            JsonNode json = objectMapper.readTree(rawResponse);
            String paymentStatus = json.path("paymentStatus").asText("");
            boolean paidFlag = "success".equalsIgnoreCase(paymentStatus)
                    || "completed".equalsIgnoreCase(paymentStatus)
                    || json.path("success").asBoolean(false);

            JsonNode amtNode = json.path("amount");
            if (!amtNode.isMissingNode() && !amtNode.isNull()) {
                BigDecimal verifiedAmt = new BigDecimal(amtNode.asText().replace(",", "").trim());
                if (verifiedAmt.compareTo(tx.getAmount()) != 0) {
                    throw new ConflictException(
                            "Fonepay verified amount mismatch for " + tx.getInternalRef()
                                    + ": expected " + tx.getAmount() + ", got " + verifiedAmt);
                }
            } else if (!isBlank(callbackParams.get("amount"))) {
                validateOptionalAmount(tx, callbackParams.get("amount"), "Fonepay Dynamic QR");
            }

            String traceId = firstNonBlank(
                    json.path("traceId").asText(null),
                    callbackParams.get("traceId"),
                    tx.getProviderRef(),
                    tx.getInternalRef());

            PaymentStatus mapped = paidFlag ? PaymentStatus.CONFIRMED
                    : ("pending".equalsIgnoreCase(paymentStatus) ? PaymentStatus.PENDING : PaymentStatus.FAILED);

            String sanitizedRes = String.format(
                    "{\"prn\":\"%s\",\"paymentStatus\":\"%s\",\"traceId\":\"%s\"}",
                    tx.getInternalRef(), paymentStatus, traceId);

            return new ProviderCallResult(mapped, traceId, tx.getQrPayload(), null, null, null, sanitizedRes);
        } catch (ConflictException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ConflictException("Failed to verify Fonepay Dynamic QR status: " + ex.getMessage());
        }
    }

    private static void validateOptionalAmount(PaymentTransaction tx, String rawAmount, String label) {
        if (isBlank(rawAmount)) {
            return;
        }
        BigDecimal amt = new BigDecimal(rawAmount.replace(",", "").trim());
        if (amt.compareTo(tx.getAmount()) != 0) {
            throw new ConflictException(label + " amount mismatch: expected " + tx.getAmount() + ", got " + amt);
        }
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    private static boolean isBlank(String v) {
        return v == null || v.isBlank();
    }
}
