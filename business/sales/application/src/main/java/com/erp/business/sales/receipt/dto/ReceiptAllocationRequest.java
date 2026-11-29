package com.erp.business.sales.receipt.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Line-level invoice settlement request in a multi-invoice customer receipt.
 */
public record ReceiptAllocationRequest(

        @NotNull(message = "Sales invoice id is required")
        @Positive(message = "Sales invoice id must be positive")
        Long invoiceId,

        @NotNull(message = "Allocated amount is required")
        @DecimalMin(value = "0.0001", message = "Allocated amount must be greater than zero")
        BigDecimal allocatedAmount,

        BigDecimal discountAmount,

        @Size(max = 500)
        String notes
) {
}

