package com.erp.platform.shared.payment;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Domain/application event published via Spring {@code ApplicationEventPublisher}
 * after a payment transaction is confirmed via server-side gateway verification or webhook.
 */
public record PaymentVerifiedEvent(
        Long transactionId,
        Long tenantId,
        Long companyId,
        Long branchId,
        PaymentProviderType provider,
        PaymentSourceType sourceType,
        Long sourceId,
        String internalRef,
        String providerRef,
        BigDecimal amount,
        String currency,
        Long clearingAccountId,
        Instant verifiedAt
) {
}

