package com.erp.business.sales.invoice.dto;

import com.erp.business.sales.invoice.domain.VatType;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One printed line of a tax invoice: what was sold and its VAT.
 */
public record TaxInvoiceLineView(
        Integer lineNumber,
        String hsCode,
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
        String batchNumber,
        LocalDate expiryDate,
        String serialNumber,
        LocalDate warrantyUntil
) {
    public TaxInvoiceLineView(
            Integer lineNumber,
            String hsCode,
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
            BigDecimal exciseAmount
    ) {
        this(lineNumber, hsCode, itemCode, itemName, uomCode, quantity, unitPrice,
                discountPercentage, vatType, vatRate, lineAmount, vatAmount, exciseAmount,
                null, null, null, null);
    }

    public TaxInvoiceLineView(
            Integer lineNumber,
            String hsCode,
            String itemCode,
            String itemName,
            String uomCode,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal discountPercentage,
            VatType vatType,
            BigDecimal vatRate,
            BigDecimal lineAmount,
            BigDecimal vatAmount
    ) {
        this(lineNumber, hsCode, itemCode, itemName, uomCode, quantity, unitPrice,
                discountPercentage, vatType, vatRate, lineAmount, vatAmount, BigDecimal.ZERO,
                null, null, null, null);
    }
}
