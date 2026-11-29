package com.erp.business.pos.invoice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CreatePosInvoiceRequest(
        @NotNull UUID idempotencyKey,
        @NotNull Long registerId,
        @NotNull Long sessionId,
        Long customerId,
        @Pattern(regexp = "^$|^[0-9]{9}$", message = "Customer PAN must be exactly 9 numeric digits")
        String customerPan,
        @NotNull String paymentMethod,
        @DecimalMin(value = "0.00", message = "Tendered amount must not be negative")
        BigDecimal tenderedAmount,
        @DecimalMin(value = "0.00", message = "Change amount must not be negative")
        BigDecimal changeAmount,
        @NotEmpty @Valid List<InvoiceLine> items
) {
    public record InvoiceLine(
        @NotNull Long itemId,
        String uomCode,
        @NotNull @DecimalMin(value = "0.0001", message = "Quantity must be greater than zero") BigDecimal quantity,
        @NotNull @DecimalMin(value = "0.00", message = "Unit price must not be negative") BigDecimal unitPrice,
        @DecimalMin(value = "0.00", message = "Discount amount must not be negative") BigDecimal discountAmount,
        boolean isTaxable
    ) {
    }
}
