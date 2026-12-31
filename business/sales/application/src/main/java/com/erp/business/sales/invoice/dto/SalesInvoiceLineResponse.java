package com.erp.business.sales.invoice.dto;

import com.erp.business.sales.invoice.domain.VatType;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Read model for one sales-invoice line, including its VAT treatment.
 */
public record SalesInvoiceLineResponse(
        Long id,
        Integer lineNumber,
        Long itemId,
        String itemCode,
        String itemName,
        String uomCode,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal discountPercentage,
        VatType vatType,
        BigDecimal vatRate,
        BigDecimal lineAmount,
        BigDecimal vatAmount,
        BigDecimal exciseAmount,
        String description,
        String batchNumber,
        LocalDate expiryDate,
        String serialNumber,
        LocalDate warrantyUntil,
        BigDecimal freeQty
) {
    public SalesInvoiceLineResponse(
            Long id,
            Integer lineNumber,
            Long itemId,
            String itemCode,
            String itemName,
            String uomCode,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal discountPercentage,
            VatType vatType,
            BigDecimal vatRate,
            BigDecimal lineAmount,
            BigDecimal vatAmount,
            BigDecimal exciseAmount,
            String description,
            String batchNumber,
            LocalDate expiryDate,
            String serialNumber,
            LocalDate warrantyUntil
    ) {
        this(id, lineNumber, itemId, itemCode, itemName, uomCode, quantity, unitPrice,
                discountPercentage, vatType, vatRate, lineAmount, vatAmount, exciseAmount, description,
                batchNumber, expiryDate, serialNumber, warrantyUntil, BigDecimal.ZERO);
    }

    public SalesInvoiceLineResponse(
            Long id,
            Integer lineNumber,
            Long itemId,
            String itemCode,
            String itemName,
            String uomCode,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal discountPercentage,
            VatType vatType,
            BigDecimal vatRate,
            BigDecimal lineAmount,
            BigDecimal vatAmount,
            BigDecimal exciseAmount,
            String description
    ) {
        this(id, lineNumber, itemId, itemCode, itemName, uomCode, quantity, unitPrice,
                discountPercentage, vatType, vatRate, lineAmount, vatAmount, exciseAmount, description,
                null, null, null, null, BigDecimal.ZERO);
    }

    public SalesInvoiceLineResponse(
            Long id,
            Integer lineNumber,
            Long itemId,
            String itemCode,
            String itemName,
            String uomCode,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal discountPercentage,
            VatType vatType,
            BigDecimal vatRate,
            BigDecimal lineAmount,
            BigDecimal vatAmount,
            String description
    ) {
        this(id, lineNumber, itemId, itemCode, itemName, uomCode, quantity, unitPrice,
                discountPercentage, vatType, vatRate, lineAmount, vatAmount, BigDecimal.ZERO, description,
                null, null, null, null, BigDecimal.ZERO);
    }
}
