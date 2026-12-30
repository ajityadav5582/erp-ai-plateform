package com.erpai.integration.payment.application;

import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentStatus;
import com.erpai.integration.payment.domain.PaymentTransaction;
import com.erpai.integration.payment.domain.TenantPaymentConfig;

import java.time.Instant;
import java.util.Map;

/**
 * Provider-specific payment gateway strategy implemented by eSewa, Khalti, Fonepay, and Bank Transfer adapters.
 */
public interface PaymentProviderStrategy {

    PaymentProviderType providerType();

    ProviderCallResult initiate(TenantPaymentConfig config, PaymentTransaction tx);

    ProviderCallResult verify(TenantPaymentConfig config, PaymentTransaction tx, Map<String, String> callbackParams);

    void validateConfig(TenantPaymentConfig config);

    record ProviderCallResult(
            PaymentStatus status,
            String providerRef,
            String qrPayload,
            String redirectUrl,
            Instant expiresAt,
            String sanitizedRequest,
            String sanitizedResponse,
            Map<String, String> formFields
    ) {
        public ProviderCallResult(
                PaymentStatus status,
                String providerRef,
                String qrPayload,
                String redirectUrl,
                Instant expiresAt,
                String sanitizedRequest,
                String sanitizedResponse) {
            this(status, providerRef, qrPayload, redirectUrl, expiresAt, sanitizedRequest, sanitizedResponse, null);
        }
    }
}
