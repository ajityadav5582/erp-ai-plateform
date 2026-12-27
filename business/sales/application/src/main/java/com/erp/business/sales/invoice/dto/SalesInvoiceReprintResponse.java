package com.erp.business.sales.invoice.dto;

import java.time.Instant;

/**
 * Response returned when recording a print or reprint of a sales invoice.
 * Mirrors POS {@code ReprintResponseDto}.
 */
public record SalesInvoiceReprintResponse(
        boolean isCopyOfOriginal,
        int copyNumber,
        int printCount,
        Instant firstPrintedAt
) {
    public SalesInvoiceReprintResponse(boolean isCopyOfOriginal, int copyNumber, int printCount) {
        this(isCopyOfOriginal, copyNumber, printCount, null);
    }
}
