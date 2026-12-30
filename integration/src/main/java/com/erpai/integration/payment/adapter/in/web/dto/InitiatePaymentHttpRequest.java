package com.erpai.integration.payment.adapter.in.web.dto;

import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentSourceType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record InitiatePaymentHttpRequest(
        Long branchId,
        @NotNull PaymentProviderType provider,
        @NotNull PaymentSourceType sourceType,
        Long sourceId,
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        String currency,
        @NotBlank String idempotencyKey,
        String description,
        String returnUrl,
        String failureUrl,
        String customerName,
        String customerPhone
) {
}
