package com.erp.business.sales.invoice.dto;

import java.time.LocalDate;

/**
 * Date bounds and Nepal IRD compliance constraints for creating or issuing sales invoices.
 */
public record InvoiceDateConstraintsResponse(
        LocalDate today,
        LocalDate fiscalYearStartDate,
        LocalDate fiscalYearEndDate,
        boolean fiscalYearLocked,
        String fiscalYearCode,
        LocalDate booksStartDate,
        LocalDate booksLockDate,
        LocalDate lastIssuedInvoiceDate,
        LocalDate effectiveMinDate,
        LocalDate effectiveMaxDate
) {
}
