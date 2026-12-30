package com.erp.platform.shared.payment;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Result returned after creating or resuming a payment intent.
 */
public record PaymentIntentResponse(
        Long transactionId,
        String internalRef,
        String providerRef,
        PaymentProviderType provider,
        PaymentMode mode,
        PaymentQrMode qrMode,
        PaymentStatus status,
        BigDecimal amount,
        String currency,
        String qrPayload,
        String redirectUrl,
        String bankAccountName,
        String bankAccountNumber,
        String bankName,
        Long clearingAccountId,
        Instant expiresAt
) {
}

