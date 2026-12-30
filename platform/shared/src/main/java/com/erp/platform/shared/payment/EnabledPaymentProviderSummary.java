package com.erp.platform.shared.payment;

/**
 * Enabled payment provider summary resolved for a specific company/branch context.
 */
public record EnabledPaymentProviderSummary(
        PaymentProviderType provider,
        PaymentMode mode,
        PaymentQrMode qrMode,
        String bankAccountName,
        String bankAccountNumber,
        String bankName,
        String staticQrPayload,
        Long clearingAccountId
) {
}

