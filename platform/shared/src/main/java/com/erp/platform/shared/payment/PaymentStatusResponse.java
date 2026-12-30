package com.erp.platform.shared.payment;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Read-only status snapshot of a payment transaction.
 */
public record PaymentStatusResponse(
        Long transactionId,
        String internalRef,
        String providerRef,
        PaymentProviderType provider,
        PaymentSourceType sourceType,
        Long sourceId,
        PaymentStatus status,
        BigDecimal amount,
        String currency,
        Long clearingAccountId,
        Instant verifiedAt,
        Instant expiresAt
) {
}

