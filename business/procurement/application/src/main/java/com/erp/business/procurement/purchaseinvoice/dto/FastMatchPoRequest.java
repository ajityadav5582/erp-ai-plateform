package com.erp.business.procurement.purchaseinvoice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Fast-match request: records both goods receipt and supplier tax invoice in one
 * atomic transaction against an approved purchase order when delivery and bill arrive together.
 */
public record FastMatchPoRequest(
        @NotNull(message = "Purchase order ID is required")
        @Positive(message = "Purchase order ID must be positive")
        Long purchaseOrderId,

        @NotBlank(message = "Supplier invoice number is required")
        @Size(max = 60, message = "Invoice number must not exceed 60 characters")
        String invoiceNumber,

        LocalDate invoiceDate,
        LocalDate dueDate,

        Long warehouseId,
        String deliveryChallanNo,
        String notes,
        Boolean applyVat,

        @Valid
        List<Line> lines
) {
    public FastMatchPoRequest(
            Long purchaseOrderId,
            String invoiceNumber,
            LocalDate invoiceDate,
            LocalDate dueDate,
            Long warehouseId,
            String deliveryChallanNo,
            String notes,
            Boolean applyVat
    ) {
        this(purchaseOrderId, invoiceNumber, invoiceDate, dueDate, warehouseId, deliveryChallanNo, notes, applyVat, null);
    }

    public FastMatchPoRequest(
            Long purchaseOrderId,
            String invoiceNumber,
            LocalDate invoiceDate,
            LocalDate dueDate,
            Long warehouseId,
            String deliveryChallanNo,
            String notes
    ) {
        this(purchaseOrderId, invoiceNumber, invoiceDate, dueDate, warehouseId, deliveryChallanNo, notes, null, null);
    }

    public record Line(
            @NotNull(message = "Line number is required")
            @Positive(message = "Line number must be positive")
            Integer lineNumber,

            @Positive(message = "Received quantity must be positive")
            BigDecimal receivedQuantity,

            @DecimalMin(value = "0", message = "Free quantity cannot be negative")
            BigDecimal freeQty,

            @Size(max = 100)
            String batchNumber,

            LocalDate manufacturedDate,
            LocalDate expiryDate
    ) {
    }
}

