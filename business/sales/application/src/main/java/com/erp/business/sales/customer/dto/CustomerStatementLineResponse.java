package com.erp.business.sales.customer.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A single chronological transaction line in the customer's running statement of account.
 */
public record CustomerStatementLineResponse(
        LocalDate date,
        String documentType,      // "INVOICE", "RECEIPT", "CREDIT_NOTE"
        Long documentId,
        String documentNumber,    // e.g. "INV-2026-001", "REC-0001", "CN-0001"
        String referenceNumber,   // customer PO # or payment ref
        String description,
        BigDecimal debitAmount,   // invoices increase customer receivable (due)
        BigDecimal creditAmount,  // receipts & credit notes reduce customer receivable
        BigDecimal runningBalance
) {
}

