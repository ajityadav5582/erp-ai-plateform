package com.erp.business.sales.invoice.dto;

/**
 * Response returned when recording a print or reprint of a sales invoice.
 * Mirrors POS {@code ReprintResponseDto}.
 */
public record SalesInvoiceReprintResponse(
        boolean isCopyOfOriginal,
        int copyNumber,
        int printCount
) {
}
