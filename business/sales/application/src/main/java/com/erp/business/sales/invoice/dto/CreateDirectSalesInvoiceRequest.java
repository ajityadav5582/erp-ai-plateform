package com.erp.business.sales.invoice.dto;

import com.erp.business.sales.invoice.domain.SalesInvoiceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * Payload to create and issue a direct sales (tax) invoice without requiring a pre-existing SalesOrder.
 */
public record CreateDirectSalesInvoiceRequest(

        Long customerId,

        @Size(max = 255, message = "Customer name must not exceed 255 characters")
        String customerName,

        @Pattern(regexp = "^$|^[0-9]{9}$", message = "Customer PAN must be exactly 9 numeric digits")
        @Size(max = 16, message = "Customer PAN must not exceed 16 characters")
        String customerPanNumber,

        Long branchId,

        Long warehouseId,

        @NotNull(message = "Invoice date is required")
        LocalDate invoiceDate,

        LocalDate dueDate,

        Boolean isSettled,

        String paymentMethod,

        String paymentReference,

        @Size(max = 2000, message = "Notes must not exceed 2000 characters")
        String notes,

        @NotEmpty(message = "At least one invoice line is required")
        @Valid
        List<InvoiceLineRequest> lines,

        Long fiscalYearId,

        Boolean suppressAccountingEvent,

        SalesInvoiceType invoiceType,

        LocalDate transactionDate
) {
    public CreateDirectSalesInvoiceRequest(Long customerId, String customerName, String customerPanNumber,
                                           Long branchId, Long warehouseId, LocalDate invoiceDate, LocalDate dueDate,
                                           Boolean isSettled, String paymentMethod, String paymentReference,
                                           String notes, List<InvoiceLineRequest> lines, Long fiscalYearId,
                                           Boolean suppressAccountingEvent, SalesInvoiceType invoiceType) {
        this(customerId, customerName, customerPanNumber, branchId, warehouseId, invoiceDate, dueDate, isSettled,
                paymentMethod, paymentReference, notes, lines, fiscalYearId, suppressAccountingEvent, invoiceType, null);
    }

    public CreateDirectSalesInvoiceRequest(Long customerId, String customerName, String customerPanNumber,
                                           Long branchId, Long warehouseId, LocalDate invoiceDate, LocalDate dueDate,
                                           Boolean isSettled, String paymentMethod, String paymentReference,
                                           String notes, List<InvoiceLineRequest> lines, Long fiscalYearId,
                                           Boolean suppressAccountingEvent) {
        this(customerId, customerName, customerPanNumber, branchId, warehouseId, invoiceDate, dueDate, isSettled,
                paymentMethod, paymentReference, notes, lines, fiscalYearId, suppressAccountingEvent, null, null);
    }

    public CreateDirectSalesInvoiceRequest(Long customerId, String customerName, String customerPanNumber,
                                           Long branchId, Long warehouseId, LocalDate invoiceDate, LocalDate dueDate,
                                           Boolean isSettled, String paymentMethod, String paymentReference,
                                           String notes, List<InvoiceLineRequest> lines, Long fiscalYearId) {
        this(customerId, customerName, customerPanNumber, branchId, warehouseId, invoiceDate, dueDate, isSettled,
                paymentMethod, paymentReference, notes, lines, fiscalYearId, null, null, null);
    }

    public CreateDirectSalesInvoiceRequest(Long customerId, String customerName, String customerPanNumber,
                                           Long branchId, Long warehouseId, LocalDate invoiceDate, LocalDate dueDate,
                                           Boolean isSettled, String paymentMethod, String paymentReference,
                                           String notes, List<InvoiceLineRequest> lines) {
        this(customerId, customerName, customerPanNumber, branchId, warehouseId, invoiceDate, dueDate, isSettled,
                paymentMethod, paymentReference, notes, lines, null, null, null, null);
    }

    public CreateDirectSalesInvoiceRequest(Long customerId, String customerName, String customerPanNumber,
                                           Long warehouseId, LocalDate invoiceDate, LocalDate dueDate,
                                           Boolean isSettled, String paymentMethod, String paymentReference,
                                           String notes, List<InvoiceLineRequest> lines) {
        this(customerId, customerName, customerPanNumber, null, warehouseId, invoiceDate, dueDate, isSettled,
                paymentMethod, paymentReference, notes, lines, null, null, null, null);
    }
}

