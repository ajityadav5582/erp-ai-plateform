package com.erp.business.reports.vat.annex9;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Official Government of Nepal IRD Annex 9 Sales Return / Credit Note Register
 * (नेपाल सरकार, आन्तरिक राजस्व विभाग - अनुसूची ९: बिक्री फिर्ता खाता / क्रेडिट नोट विवरण).
 * Compliant with Nepal VAT Rules 2052, Rule 23(1).
 */
public record Annex9CreditNoteResponse(
        String companyName,
        String companyPan,
        String fiscalYearCode,
        int nepaliMonth,
        String nepaliMonthName,
        String fromDateNp,
        String toDateNp,
        List<CreditNoteRow> entries,
        BigDecimal totalTaxableAmount,
        BigDecimal totalExemptAmount,
        BigDecimal totalVatAmount,
        BigDecimal grandTotalAmount,
        int totalRecords
) {
    public record CreditNoteRow(
            Long id,
            String creditNoteNumber,
            LocalDate returnDate,
            String returnDateNp,
            String originalInvoiceNumber,
            String customerName,
            String customerPan,
            String itemDescription,
            String uomCode,
            BigDecimal returnQuantity,
            BigDecimal taxableAmount,
            BigDecimal exemptAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount,
            String reason,
            String status,
            String source // "WHOLESALE" or "POS"
    ) {}
}

