package com.erp.business.sales.receipt.dto;

import com.erp.business.sales.receipt.domain.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Payload to record a customer receipt against an invoice or as an advance / multi-invoice payment.
 *
 * <p>Supports both:
 * <ul>
 *   <li>Single invoice settlement (legacy/convenience): supply {@code invoiceId} and {@code amount}.</li>
 *   <li>Multi-invoice settlement or advance: supply {@code customerId}, {@code amount}, and optional {@code allocations}.</li>
 * </ul>
 */
public record CreateReceiptRequest(

        /** Legacy/shortcut: single invoice being settled. Null for multi-invoice or advance receipts. */
        @Positive(message = "Invoice id must be positive")
        Long invoiceId,

        /** Customer making the payment. Required when making multi-invoice or advance receipts. */
        @Positive(message = "Customer id must be positive")
        Long customerId,

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.0001", message = "Amount must be greater than zero")
        @Digits(integer = 13, fraction = 4, message = "Amount has too many digits")
        BigDecimal amount,

        @NotNull(message = "Payment method is required")
        PaymentMethod paymentMethod,

        @NotNull(message = "Receipt date is required")
        LocalDate receiptDate,

        @Size(max = 100, message = "Reference must not exceed 100 characters")
        String reference,

        @Size(max = 2000, message = "Notes must not exceed 2000 characters")
        String notes,

        /** Line-level invoice settlements for multi-invoice receipts. */
        @Valid
        List<ReceiptAllocationRequest> allocations,

        boolean autoAllocate,

        boolean isPostDated,

        LocalDate chequeDate
) {
    public CreateReceiptRequest(Long invoiceId, Long customerId, BigDecimal amount, PaymentMethod paymentMethod,
                                LocalDate receiptDate, String reference, String notes,
                                List<ReceiptAllocationRequest> allocations) {
        this(invoiceId, customerId, amount, paymentMethod, receiptDate, reference, notes, allocations, false, false, null);
    }
}
