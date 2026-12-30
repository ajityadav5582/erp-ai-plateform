package com.erpai.integration.payment.adapter.out.gateway.esewa;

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
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class EsewaPaymentAdapter implements PaymentProviderStrategy {

    private static final String SANDBOX_FORM_URL = "https://rc-epay.esewa.com.np/api/epay/main/v2/form";
    private static final String LIVE_FORM_URL = "https://epay.esewa.com.np/api/epay/main/v2/form";
    private static final String SANDBOX_STATUS_URL = "https://rc.esewa.com.np/api/epay/transaction/status/";
    private static final String LIVE_STATUS_URL = "https://epay.esewa.com.np/api/epay/transaction/status/";
    private static final String DEFAULT_SUCCESS_URL = "https://erp.local/payments/esewa/success";
    private static final String DEFAULT_FAILURE_URL = "https://erp.local/payments/esewa/failure";

    private final RestClient restClient;
    private final AesGcmCryptoAdapter cryptoAdapter;
    private final ObjectMapper objectMapper;

    @Autowired
    public EsewaPaymentAdapter(
            @Qualifier("paymentRestClient") RestClient restClient,
            AesGcmCryptoAdapter cryptoAdapter,
            ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.cryptoAdapter = cryptoAdapter;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    public EsewaPaymentAdapter(RestClient restClient, AesGcmCryptoAdapter cryptoAdapter) {
        this(restClient, cryptoAdapter, new ObjectMapper());
    }

    @Override
    public PaymentProviderType providerType() {
        return PaymentProviderType.ESEWA;
    }

    @Override
    public void validateConfig(TenantPaymentConfig config) {
        if (config.getQrMode() == PaymentQrMode.STATIC_QR) {
            if (isBlank(config.getStaticQrPayload()) && isBlank(config.getMerchantCode())) {
                throw new ValidationException("eSewa Static QR requires staticQrPayload or product code");
            }
            return;
        }
        if (isBlank(config.getMerchantCode())) {
            throw new ValidationException("eSewa Product Code (merchantCode) is required");
        }
        if (isBlank(config.getEncryptedSecretKey())) {
            throw new ValidationException("eSewa Secret Key is required");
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

        String baseFormUrl = config.getMode() == PaymentMode.LIVE ? LIVE_FORM_URL : SANDBOX_FORM_URL;
        Map<String, String> formFields = buildFormFields(config, tx);
        String formattedAmount = formFields.get("total_amount");

        String sanitizedReq = String.format(
                "{\"product_code\":\"%s\",\"transaction_uuid\":\"%s\",\"total_amount\":\"%s\",\"mode\":\"%s\"}",
                config.getMerchantCode(), tx.getInternalRef(), formattedAmount, config.getMode());
        String sanitizedRes = "{\"status\":\"PENDING\",\"signed_field_names\":\"total_amount,transaction_uuid,product_code\"}";

        return new ProviderCallResult(
                PaymentStatus.PENDING,
                tx.getInternalRef(),
                null,
                baseFormUrl,
                expiresAt,
                sanitizedReq,
                sanitizedRes,
                formFields
        );
    }

    /**
     * Builds the ordered eSewa ePay v2 POST form fields preserving raw Base64 signature characters.
     */
    public Map<String, String> buildFormFields(TenantPaymentConfig config, PaymentTransaction tx) {
        String secretKey = cryptoAdapter.decrypt(config.getEncryptedSecretKey());
        String formattedAmount = EsewaSignatureHelper.formatAmount(tx.getAmount());
        String signature = EsewaSignatureHelper.signPaymentRequest(
                tx.getAmount(), tx.getInternalRef(), config.getMerchantCode(), secretKey);

        String successUrl = extractRequestUrl(tx.getRawRequestSanitized(), "returnUrl", DEFAULT_SUCCESS_URL);
        String failureUrl = extractRequestUrl(tx.getRawRequestSanitized(), "failureUrl", DEFAULT_FAILURE_URL);

        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("amount", formattedAmount);
        fields.put("tax_amount", "0");
        fields.put("total_amount", formattedAmount);
        fields.put("transaction_uuid", tx.getInternalRef());
        fields.put("product_code", config.getMerchantCode());
        fields.put("product_service_charge", "0");
        fields.put("product_delivery_charge", "0");
        fields.put("success_url", successUrl);
        fields.put("failure_url", failureUrl);
        fields.put("signed_field_names", "total_amount,transaction_uuid,product_code");
        fields.put("signature", signature);
        return Collections.unmodifiableMap(fields);
    }

    private String extractRequestUrl(String rawRequestJson, String fieldName, String fallback) {
        if (isBlank(rawRequestJson)) {
            return fallback;
        }
        try {
            JsonNode node = objectMapper.readTree(rawRequestJson).path(fieldName);
            String val = node.isTextual() ? node.asText() : null;
            if (isBlank(val)) {
                return fallback;
            }
            return stripQueryString(val.trim(), fallback);
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static String stripQueryString(String url, String fallback) {
        int qIdx = url.indexOf('?');
        String clean = (qIdx >= 0 ? url.substring(0, qIdx) : url).trim();
        return clean.isEmpty() ? fallback : clean;
    }

    @Override
    public ProviderCallResult verify(TenantPaymentConfig config, PaymentTransaction tx, Map<String, String> callbackParams) {
        validateConfig(config);

        if (config.getQrMode() == PaymentQrMode.STATIC_QR) {
            String ref = callbackParams.getOrDefault("refId", callbackParams.getOrDefault("reference", ""));
            if (isBlank(ref)) {
                throw new ValidationException("Manual reference ID is required for eSewa Static QR confirmation");
            }
            return new ProviderCallResult(
                    PaymentStatus.CONFIRMED, ref.trim(), config.getStaticQrPayload(), null, null, null,
                    "{\"mode\":\"STATIC_QR\",\"status\":\"COMPLETE\"}");
        }

        String statusBaseUrl = config.getMode() == PaymentMode.LIVE ? LIVE_STATUS_URL : SANDBOX_STATUS_URL;
        String formattedAmount = EsewaSignatureHelper.formatAmount(tx.getAmount());
        String statusUrl = UriComponentsBuilder.fromUriString(statusBaseUrl)
                .queryParam("product_code", config.getMerchantCode())
                .queryParam("total_amount", formattedAmount)
                .queryParam("transaction_uuid", tx.getInternalRef())
                .build()
                .encode()
                .toUriString();

        String rawBody = restClient.get()
                .uri(statusUrl)
                .retrieve()
                .body(String.class);

        try {
            JsonNode json = objectMapper.readTree(rawBody);
            String remoteStatus = json.path("status").asText("");
            String refId = json.path("ref_id").asText(json.path("refId").asText(tx.getInternalRef()));
            JsonNode amountNode = json.path("total_amount");
            BigDecimal verifiedAmount = amountNode.isMissingNode() || amountNode.isNull()
                    ? null
                    : new BigDecimal(amountNode.asText().replace(",", "").trim());

            if (verifiedAmount == null || verifiedAmount.compareTo(tx.getAmount()) != 0) {
                throw new ConflictException(
                        "eSewa verified amount mismatch for " + tx.getInternalRef()
                                + ": expected " + tx.getAmount() + ", got " + verifiedAmount);
            }

            PaymentStatus mappedStatus = mapEsewaStatus(remoteStatus);
            String sanitizedResponse = String.format(
                    "{\"status\":\"%s\",\"total_amount\":\"%s\",\"ref_id\":\"%s\"}",
                    remoteStatus, verifiedAmount.toPlainString(), refId);

            return new ProviderCallResult(mappedStatus, refId, null, null, null, null, sanitizedResponse);
        } catch (ConflictException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ConflictException("Failed to verify eSewa transaction status: " + ex.getMessage());
        }
    }

    private static PaymentStatus mapEsewaStatus(String remoteStatus) {
        if ("COMPLETE".equalsIgnoreCase(remoteStatus)) {
            return PaymentStatus.CONFIRMED;
        }
        if ("PENDING".equalsIgnoreCase(remoteStatus) || "AMBIGUOUS".equalsIgnoreCase(remoteStatus)) {
            return PaymentStatus.PENDING;
        }
        return PaymentStatus.FAILED;
    }

    private static boolean isBlank(String v) {
        return v == null || v.isBlank();
    }
}
