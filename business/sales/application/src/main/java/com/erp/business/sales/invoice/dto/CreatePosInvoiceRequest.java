package com.erp.business.sales.invoice.dto;

import com.erp.business.sales.invoice.domain.SalesInvoiceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CreatePosInvoiceRequest(
        @NotNull Long posTransactionId,
        Long customerId,
        String customerCode,
        String customerName,
        @Pattern(regexp = "^$|^[0-9]{9}$", message = "Customer PAN must be exactly 9 numeric digits")
        String customerPanNumber,
        @NotNull LocalDate invoiceDate,
        String notes,
        @NotEmpty @Valid List<InvoiceLineRequest> lines,
        @DecimalMin(value = "0.00", message = "Discount amount must not be negative")
        BigDecimal discountAmount,
        @DecimalMin(value = "0.00", message = "Service charge amount must not be negative")
        BigDecimal serviceChargeAmount,
        @DecimalMin(value = "0.00", message = "Delivery charge must not be negative")
        BigDecimal deliveryCharge,
        Long branchId,
        String paymentMethod,
        BigDecimal splitCashAmount,
        BigDecimal splitDigitalAmount,
        SalesInvoiceType invoiceType
) {
    public CreatePosInvoiceRequest(Long posTransactionId, Long customerId, String customerCode, String customerName,
                                  String customerPanNumber, LocalDate invoiceDate, String notes,
                                  List<InvoiceLineRequest> lines, BigDecimal discountAmount,
                                  BigDecimal serviceChargeAmount, BigDecimal deliveryCharge, Long branchId,
                                  String paymentMethod, BigDecimal splitCashAmount, BigDecimal splitDigitalAmount) {
        this(posTransactionId, customerId, customerCode, customerName, customerPanNumber, invoiceDate, notes,
                lines, discountAmount, serviceChargeAmount, deliveryCharge, branchId,
                paymentMethod, splitCashAmount, splitDigitalAmount, null);
    }

    public CreatePosInvoiceRequest(Long posTransactionId, Long customerId, String customerCode, String customerName,
                                  String customerPanNumber, LocalDate invoiceDate, String notes,
                                  List<InvoiceLineRequest> lines, BigDecimal discountAmount,
                                  BigDecimal serviceChargeAmount, BigDecimal deliveryCharge, Long branchId) {
        this(posTransactionId, customerId, customerCode, customerName, customerPanNumber, invoiceDate, notes,
                lines, discountAmount, serviceChargeAmount, deliveryCharge, branchId, "CASH", BigDecimal.ZERO, BigDecimal.ZERO, null);
    }
    public CreatePosInvoiceRequest(Long posTransactionId, Long customerId, String customerName,
                                  String customerPanNumber, LocalDate invoiceDate, String notes,
                                  List<InvoiceLineRequest> lines) {
        this(posTransactionId, customerId, null, customerName, customerPanNumber, invoiceDate, notes, lines,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, "CASH", BigDecimal.ZERO, BigDecimal.ZERO, null);
    }

    public CreatePosInvoiceRequest(Long posTransactionId, Long customerId, String customerName,
                                  String customerPanNumber, LocalDate invoiceDate, String notes,
                                  List<InvoiceLineRequest> lines,
                                  BigDecimal discountAmount, BigDecimal serviceChargeAmount, BigDecimal deliveryCharge) {
        this(posTransactionId, customerId, null, customerName, customerPanNumber, invoiceDate, notes, lines,
                discountAmount, serviceChargeAmount, deliveryCharge, null, "CASH", BigDecimal.ZERO, BigDecimal.ZERO, null);
    }
}
