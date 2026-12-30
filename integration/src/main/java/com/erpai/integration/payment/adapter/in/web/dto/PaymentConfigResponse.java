package com.erpai.integration.payment.adapter.in.web.dto;

import com.erp.platform.shared.payment.PaymentMode;
import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentQrMode;

import java.time.Instant;

/**
 * Sanitized payment configuration response; never exposes plaintext or encrypted secrets.
 */
public record PaymentConfigResponse(
        Long id,
        Long tenantId,
        Long companyId,
        Long branchId,
        PaymentProviderType provider,
        PaymentMode mode,
        PaymentQrMode qrMode,
        String merchantCode,
        String terminalId,
        String apiUsername,
        boolean hasSecretKey,
        String secretKeyMasked,
        String staticQrPayload,
        String bankAccountName,
        String bankAccountNumber,
        String bankName,
        Long clearingAccountId,
        boolean enabled,
        Instant lastVerifiedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
