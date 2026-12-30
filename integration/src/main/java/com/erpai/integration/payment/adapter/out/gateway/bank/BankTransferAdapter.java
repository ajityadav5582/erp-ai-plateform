package com.erpai.integration.payment.adapter.out.gateway.bank;

import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentStatus;
import com.erpai.integration.payment.application.PaymentProviderStrategy;
import com.erpai.integration.payment.domain.PaymentTransaction;
import com.erpai.integration.payment.domain.TenantPaymentConfig;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

@Component
public class BankTransferAdapter implements PaymentProviderStrategy {

    @Override
    public PaymentProviderType providerType() {
        return PaymentProviderType.BANK_TRANSFER;
    }

    @Override
    public void validateConfig(TenantPaymentConfig config) {
        if (isBlank(config.getBankName())
                || isBlank(config.getBankAccountName())
                || isBlank(config.getBankAccountNumber())) {
            throw new ValidationException(
                    "Bank Transfer requires bankName, bankAccountName, and bankAccountNumber");
        }
    }

    @Override
    public ProviderCallResult initiate(TenantPaymentConfig config, PaymentTransaction tx) {
        validateConfig(config);

        String sanitizedResponse = String.format(
                "{\"bankName\":\"%s\",\"bankAccountName\":\"%s\",\"bankAccountNumber\":\"%s\",\"hasStaticQr\":%s}",
                escape(config.getBankName()),
                escape(config.getBankAccountName()),
                escape(config.getBankAccountNumber()),
                config.getStaticQrPayload() != null && !config.getStaticQrPayload().isBlank());

        return new ProviderCallResult(
                PaymentStatus.PENDING,
                tx.getInternalRef(),
                config.getStaticQrPayload(),
                null,
                Instant.now().plusSeconds(86400),
                "{\"mode\":\"BANK_TRANSFER\"}",
                sanitizedResponse
        );
    }

    @Override
    public ProviderCallResult verify(TenantPaymentConfig config, PaymentTransaction tx, Map<String, String> callbackParams) {
        validateConfig(config);

        String reference = firstNonBlank(
                callbackParams != null ? callbackParams.get("reference") : null,
                callbackParams != null ? callbackParams.get("bankReference") : null,
                callbackParams != null ? callbackParams.get("providerRef") : null,
                callbackParams != null ? callbackParams.get("transactionId") : null);

        if (isBlank(reference)) {
            throw new ValidationException("Bank transfer reference ID is required for confirmation");
        }

        String rawAmt = callbackParams != null ? callbackParams.get("amount") : null;
        if (!isBlank(rawAmt)) {
            BigDecimal amt = new BigDecimal(rawAmt.replace(",", "").trim());
            if (amt.compareTo(tx.getAmount()) != 0) {
                throw new ConflictException(
                        "Bank transfer amount mismatch: expected " + tx.getAmount() + ", got " + amt);
            }
        }

        String sanitizedResponse = String.format(
                "{\"bankName\":\"%s\",\"reference\":\"%s\",\"status\":\"CONFIRMED\"}",
                escape(config.getBankName()), escape(reference));

        return new ProviderCallResult(
                PaymentStatus.CONFIRMED,
                reference,
                config.getStaticQrPayload(),
                null,
                null,
                null,
                sanitizedResponse
        );
    }

    private static String firstNonBlank(String... values) {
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

    private static String escape(String s) {
        return s == null ? "" : s.replace("\"", "\\\"");
    }
}
