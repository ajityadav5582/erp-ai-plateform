package com.erpai.integration.payment.adapter.out.gateway.fonepay;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Fonepay Dynamic QR HMAC-SHA512 request signing and callback verification helper.
 */
public final class FonepayQrHelper {

    private static final String HMAC_SHA512 = "HmacSHA512";

    private FonepayQrHelper() {
    }

    public static String signDynamicQr(
            BigDecimal amount,
            String prn,
            String merchantCode,
            String remarks1,
            String remarks2,
            String secretKey) {
        String message = formatAmount(amount) + "," + prn + "," + merchantCode + ","
                + safe(remarks1) + "," + safe(remarks2);
        return computeHmacHex(message, secretKey);
    }

    public static boolean verifyCallbackHmac(
            String message,
            String providedHexSignature,
            String secretKey) {
        if (message == null || providedHexSignature == null || providedHexSignature.isBlank()
                || secretKey == null || secretKey.isBlank()) {
            return false;
        }
        String computed = computeHmacHex(message, secretKey);
        return MessageDigest.isEqual(
                computed.toLowerCase().getBytes(StandardCharsets.UTF_8),
                providedHexSignature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    public static String computeHmacHex(String message, String secretKey) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA512);
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), HMAC_SHA512));
            byte[] digest = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute Fonepay HMAC-SHA512 signature", ex);
        }
    }

    public static String formatAmount(BigDecimal amount) {
        return amount == null ? "0.00" : amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
