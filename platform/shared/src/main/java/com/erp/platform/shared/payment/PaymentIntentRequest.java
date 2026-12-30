package com.erp.platform.shared.payment;

import java.math.BigDecimal;

/**
 * Cross-module command for initiating a digital payment or bank-transfer intent.
 */
public record PaymentIntentRequest(
        Long tenantId,
        Long companyId,
        Long branchId,
        PaymentProviderType provider,
        PaymentSourceType sourceType,
        Long sourceId,
        BigDecimal amount,
        String currency,
        String idempotencyKey,
        String description,
        String returnUrl,
        String failureUrl,
        String customerName,
        String customerPhone,
        String initiatedBy
) {
    public String resolvedCurrency() {
        return (currency == null || currency.isBlank()) ? "NPR" : currency.trim().toUpperCase();
    }
}

