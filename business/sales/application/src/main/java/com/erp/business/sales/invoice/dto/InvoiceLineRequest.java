package com.erp.business.sales.invoice.dto;

import com.erp.business.sales.invoice.domain.VatType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * One line of a create-invoice request. The item is referenced by id; the service
 * freezes its display fields. The VAT treatment is chosen per line so a single
 * invoice can mix standard-rated, exempt and zero-rated supplies.
 */
public record InvoiceLineRequest(

        @NotNull(message = "Item is required")
        Long itemId,

        @NotBlank(message = "Unit of measure is required")
        @Size(max = 32, message = "UOM must not exceed 32 characters")
        String uomCode,

        @NotNull(message = "Quantity is required")
        @DecimalMin(value = "0.000001", message = "Quantity must be greater than zero")
        @Digits(integer = 13, fraction = 6, message = "Quantity has too many digits")
        BigDecimal quantity,

        @NotNull(message = "Unit price is required")
        @DecimalMin(value = "0", message = "Unit price must not be negative")
        @Digits(integer = 13, fraction = 4, message = "Unit price has too many digits")
        BigDecimal unitPrice,

        @DecimalMin(value = "0", message = "Discount percentage must not be negative")
        @DecimalMax(value = "100.00", message = "Discount percentage cannot exceed 100")
        @Digits(integer = 3, fraction = 2, message = "Discount percentage has too many digits")
        BigDecimal discountPercentage,

        @NotNull(message = "VAT type is required")
        VatType vatType,

        @DecimalMin(value = "0", message = "VAT rate must not be negative")
        @Digits(integer = 3, fraction = 2, message = "VAT rate has too many digits")
        BigDecimal vatRate,

        @Size(max = 500, message = "Description must not exceed 500 characters")
        String description,

        Boolean priceIncludesVat,

        @DecimalMin(value = "0", message = "Excise amount must not be negative")
        @Digits(integer = 13, fraction = 4, message = "Excise amount has too many digits")
        BigDecimal exciseAmount,

        @Size(max = 100, message = "Batch number must not exceed 100 characters")
        String batchNumber,

        List<String> serialNumbers,

        @DecimalMin(value = "0", message = "Free quantity cannot be negative")
        @Digits(integer = 13, fraction = 6, message = "Free quantity has too many digits")
        BigDecimal freeQty
) {
    public InvoiceLineRequest(
            Long itemId,
            String uomCode,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal discountPercentage,
            VatType vatType,
            BigDecimal vatRate,
            String description,
            Boolean priceIncludesVat,
            BigDecimal exciseAmount,
            String batchNumber,
            List<String> serialNumbers
    ) {
        this(itemId, uomCode, quantity, unitPrice, discountPercentage, vatType, vatRate,
                description, priceIncludesVat, exciseAmount, batchNumber, serialNumbers, BigDecimal.ZERO);
    }

    public InvoiceLineRequest(
            Long itemId,
            String uomCode,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal discountPercentage,
            VatType vatType,
            BigDecimal vatRate,
            String description,
            Boolean priceIncludesVat,
            BigDecimal exciseAmount
    ) {
        this(itemId, uomCode, quantity, unitPrice, discountPercentage, vatType, vatRate,
                description, priceIncludesVat, exciseAmount, null, null, BigDecimal.ZERO);
    }

    public InvoiceLineRequest(
            Long itemId,
            String uomCode,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal discountPercentage,
            VatType vatType,
            BigDecimal vatRate,
            String description,
            Boolean priceIncludesVat
    ) {
        this(itemId, uomCode, quantity, unitPrice, discountPercentage, vatType, vatRate,
                description, priceIncludesVat, null, null, null, BigDecimal.ZERO);
    }

    public InvoiceLineRequest(
            Long itemId,
            String uomCode,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal discountPercentage,
            VatType vatType,
            BigDecimal vatRate,
            String description
    ) {
        this(itemId, uomCode, quantity, unitPrice, discountPercentage, vatType, vatRate,
                description, null, null, null, null, BigDecimal.ZERO);
    }
}
