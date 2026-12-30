package com.erpai.integration.payment.adapter.out.gateway.esewa;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;

/**
 * eSewa ePay v2 HMAC-SHA256 signing and response verification helper.
 */
public final class EsewaSignatureHelper {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private EsewaSignatureHelper() {
    }

    public static String signPaymentRequest(
            BigDecimal totalAmount,
            String transactionUuid,
            String productCode,
            String secretKey) {
        String payload = "total_amount=" + formatAmount(totalAmount)
                + ",transaction_uuid=" + transactionUuid
                + ",product_code=" + productCode;
        return computeHmacBase64(payload, secretKey);
    }

    public static boolean verifySignedFields(
            Map<String, String> params,
            String signedFieldNames,
            String expectedSignatureBase64,
            String secretKey) {
        if (params == null || signedFieldNames == null || signedFieldNames.isBlank()
                || expectedSignatureBase64 == null || expectedSignatureBase64.isBlank()) {
            return false;
        }
        String[] fields = signedFieldNames.split(",");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            String field = fields[i].trim();
            if (i > 0) {
                sb.append(',');
            }
            sb.append(field).append('=').append(params.getOrDefault(field, ""));
        }
        String computed = computeHmacBase64(sb.toString(), secretKey);
        return MessageDigest.isEqual(
                computed.getBytes(StandardCharsets.UTF_8),
                expectedSignatureBase64.trim().getBytes(StandardCharsets.UTF_8));
    }

    public static String computeHmacBase64(String message, String secretKey) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            byte[] digest = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute eSewa HMAC-SHA256 signature", ex);
        }
    }

    public static String formatAmount(BigDecimal amount) {
        if (amount == null) {
            return "0.00";
        }
        return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
