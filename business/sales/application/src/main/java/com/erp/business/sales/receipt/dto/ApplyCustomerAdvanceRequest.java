package com.erp.business.sales.receipt.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/**
 * Request to apply an unallocated advance receipt balance against an unpaid sales invoice.
 */
public record ApplyCustomerAdvanceRequest(

        @NotNull(message = "Advance receipt ID is required")
        @Positive(message = "Advance receipt ID must be positive")
        Long advanceReceiptId,

        @Positive(message = "Sales invoice ID must be positive")
        Long salesInvoiceId,

        @NotNull(message = "Amount to apply is required")
        @DecimalMin(value = "0.0001", message = "Amount to apply must be greater than zero")
        BigDecimal amountToApply,

        BigDecimal discountAmount,

        String notes,

        boolean autoAllocate
) {
    public ApplyCustomerAdvanceRequest(Long advanceReceiptId, Long salesInvoiceId, BigDecimal amountToApply,
                                       BigDecimal discountAmount, String notes) {
        this(advanceReceiptId, salesInvoiceId, amountToApply, discountAmount, notes, false);
    }
}

