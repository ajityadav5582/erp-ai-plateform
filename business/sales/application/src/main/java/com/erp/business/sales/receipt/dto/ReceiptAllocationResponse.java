package com.erp.business.sales.receipt.dto;

import java.math.BigDecimal;

/**
 * Line-level invoice settlement response in a customer receipt.
 */
public record ReceiptAllocationResponse(
        Long id,
        Long invoiceId,
        String invoiceNumber,
        BigDecimal allocatedAmount,
        BigDecimal discountAmount,
        String notes
) {
}

