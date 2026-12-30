package com.erpai.integration.payment.adapter.in.web.dto;

import com.erp.platform.shared.payment.PaymentMode;
import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentQrMode;
import jakarta.validation.constraints.NotNull;

public record UpsertPaymentConfigRequest(
        Long branchId,
        @NotNull PaymentProviderType provider,
        PaymentMode mode,
        PaymentQrMode qrMode,
        String merchantCode,
        String terminalId,
        String apiUsername,
        String secretKey,
        String staticQrPayload,
        String bankAccountName,
        String bankAccountNumber,
        String bankName,
        Long clearingAccountId,
        Boolean enabled
) {
}
