package com.erp.business.finance.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;

/**
 * Request payload for reversing a posted Journal Voucher (उल्टो भौचर - NAS 1 / NAS 8).
 */
public record ReverseVoucherRequest(
        LocalDate reversalDate,
        @NotBlank(message = "Reversal reason (उल्टो गर्नुको कारण) is mandatory for audit trail compliance")
        String reason
) {}

