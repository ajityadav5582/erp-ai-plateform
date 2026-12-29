package com.erp.business.pos.transaction.dto;

import com.erp.business.pos.domain.PosInvoiceType;
import com.erp.business.pos.domain.PosPaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.util.List;

/**
 * Checkout payload: one atomic call that finalises a sale.
 *
 * <p><strong>Server-authoritative pricing.</strong> The caller supplies only the
 * item, the quantity and an optional line discount. The unit price and VAT are
 * re-resolved from the Inventory catalogue at checkout time, so a price that
 * drifted between add-to-cart and pay can never be honoured, and a tampered
 * client cannot write its own price.
 *
 * <p>Single tender only in v1: one {@code paymentMethod} per transaction. Split
 * tender needs product sign-off and a {@code payments[]} shape.
 *
 * @param sessionId         the open cashier session this sale belongs to
 * @param customerId        customer id; {@code null} for a walk-in sale
 * @param customerName      customer name snapshot; defaults to "Walk-in Customer"
 * @param customerPanNumber PAN for B2B tax invoices; may be null for retail
 * @param lines             the cart; at least one line
 * @param paymentMethod     how the customer is paying
 * @param amountTendered    for CASH: the amount handed over; defaults to the total
 * @param paymentReference  card approval code / wallet transaction id; may be null
 * @param notes             optional notes frozen onto the transaction
 */
public record CheckoutRequest(

        @NotNull(message = "Session is required")
        Long sessionId,

        Long tableId,

        Long customerId,

        String customerName,

        @Pattern(regexp = "^$|^[0-9]{9}$", message = "Customer PAN must be exactly 9 numeric digits")
        String customerPanNumber,

        @NotEmpty(message = "At least one item is required to check out")
        @Valid
        List<CheckoutLineRequest> lines,

        @NotNull(message = "Payment method is required")
        PosPaymentMethod paymentMethod,

        @DecimalMin(value = "0.00", message = "Amount tendered must not be negative")
        BigDecimal amountTendered,

        String paymentReference,

        String notes,

        @DecimalMin(value = "0.00", message = "Discount amount must not be negative")
        BigDecimal discountAmount,

        String discountReason,

        @DecimalMin(value = "0.00", message = "Service charge must not be negative")
        BigDecimal serviceChargeAmount,

        String roomNumber,

        String guestName,

        String splitPaymentDetails,

        @DecimalMin(value = "0.00", message = "Split cash amount must not be negative")
        BigDecimal splitCashAmount,

        @DecimalMin(value = "0.00", message = "Split digital amount must not be negative")
        BigDecimal splitDigitalAmount,

        String orderType,

        String tokenNumber,

        String deliveryPartner,

        String deliveryAddress,

        String customerPhone,

        @DecimalMin(value = "0.00", message = "Delivery charge must not be negative")
        BigDecimal deliveryCharge,

        PosInvoiceType invoiceType,

        BigDecimal roundingAmount
) {
    public CheckoutRequest(Long sessionId, Long tableId, Long customerId, String customerName, String customerPanNumber,
                           List<CheckoutLineRequest> lines, PosPaymentMethod paymentMethod, BigDecimal amountTendered,
                           String paymentReference, String notes, BigDecimal discountAmount, String discountReason,
                           BigDecimal serviceChargeAmount, String roomNumber, String guestName, String splitPaymentDetails,
                           BigDecimal splitCashAmount, BigDecimal splitDigitalAmount, String orderType, String tokenNumber,
                           String deliveryPartner, String deliveryAddress, String customerPhone, BigDecimal deliveryCharge,
                           PosInvoiceType invoiceType) {
        this(sessionId, tableId, customerId, customerName, customerPanNumber, lines, paymentMethod, amountTendered, paymentReference, notes,
                discountAmount, discountReason, serviceChargeAmount, roomNumber, guestName, splitPaymentDetails,
                splitCashAmount, splitDigitalAmount, orderType, tokenNumber, deliveryPartner, deliveryAddress,
                customerPhone, deliveryCharge, invoiceType, null);
    }

    public CheckoutRequest(Long sessionId, Long tableId, Long customerId, String customerName, String customerPanNumber,
                           List<CheckoutLineRequest> lines, PosPaymentMethod paymentMethod, BigDecimal amountTendered,
                           String paymentReference, String notes, BigDecimal discountAmount, String discountReason,
                           BigDecimal serviceChargeAmount, String roomNumber, String guestName, String splitPaymentDetails,
                           BigDecimal splitCashAmount, BigDecimal splitDigitalAmount, String orderType, String tokenNumber,
                           String deliveryPartner, String deliveryAddress, String customerPhone, BigDecimal deliveryCharge) {
        this(sessionId, tableId, customerId, customerName, customerPanNumber, lines, paymentMethod, amountTendered, paymentReference, notes,
                discountAmount, discountReason, serviceChargeAmount, roomNumber, guestName, splitPaymentDetails,
                splitCashAmount, splitDigitalAmount, orderType, tokenNumber, deliveryPartner, deliveryAddress,
                customerPhone, deliveryCharge, null, null);
    }

    public CheckoutRequest(Long sessionId, Long customerId, String customerName, String customerPanNumber,
                           List<CheckoutLineRequest> lines, PosPaymentMethod paymentMethod, BigDecimal amountTendered,
                           String paymentReference, String notes) {
        this(sessionId, null, customerId, customerName, customerPanNumber, lines, paymentMethod, amountTendered, paymentReference, notes,
                BigDecimal.ZERO, null, BigDecimal.ZERO, null, null, null, BigDecimal.ZERO, BigDecimal.ZERO, "DINE_IN", null, null, null, null, BigDecimal.ZERO, null, null);
    }

    public CheckoutRequest(Long sessionId, Long tableId, Long customerId, String customerName, String customerPanNumber,
                           List<CheckoutLineRequest> lines, PosPaymentMethod paymentMethod, BigDecimal amountTendered,
                           String paymentReference, String notes) {
        this(sessionId, tableId, customerId, customerName, customerPanNumber, lines, paymentMethod, amountTendered, paymentReference, notes,
                BigDecimal.ZERO, null, BigDecimal.ZERO, null, null, null, BigDecimal.ZERO, BigDecimal.ZERO, tableId != null ? "DINE_IN" : "TAKEAWAY", null, null, null, null, BigDecimal.ZERO, null, null);
    }

    public CheckoutRequest(Long sessionId, Long tableId, Long customerId, String customerName, String customerPanNumber,
                           List<CheckoutLineRequest> lines, PosPaymentMethod paymentMethod, BigDecimal amountTendered,
                           String paymentReference, String notes, BigDecimal discountAmount, String discountReason,
                           BigDecimal serviceChargeAmount, String roomNumber, String guestName, String splitPaymentDetails) {
        this(sessionId, tableId, customerId, customerName, customerPanNumber, lines, paymentMethod, amountTendered, paymentReference, notes,
                discountAmount, discountReason, serviceChargeAmount, roomNumber, guestName, splitPaymentDetails, BigDecimal.ZERO, BigDecimal.ZERO,
                tableId != null ? "DINE_IN" : "TAKEAWAY", null, null, null, null, BigDecimal.ZERO, null, null);
    }
}
