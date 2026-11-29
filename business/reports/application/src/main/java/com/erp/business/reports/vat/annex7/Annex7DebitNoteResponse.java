package com.erp.business.reports.vat.annex7;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Official Government of Nepal IRD Annex 7 Purchase Return / Debit Note Register
 * (नेपाल सरकार, आन्तरिक राजस्व विभाग - अनुसूची ७: खरिद फिर्ता खाता).
 */
public record Annex7DebitNoteResponse(
        String companyName,
        String companyPan,
        String fiscalYearCode,
        int nepaliMonth,
        String nepaliMonthName,
        String fromDateNp,
        String toDateNp,
        List<DebitNoteRow> entries,
        BigDecimal totalTaxableAmount,
        BigDecimal totalExemptAmount,
        BigDecimal totalVatAmount,
        BigDecimal grandTotalAmount,
        int totalRecords
) {
    public record DebitNoteRow(
            Long id,
            String debitNoteNumber,
            LocalDate returnDate,
            String returnDateNp,
            String originalInvoiceNumber,
            String supplierName,
            String supplierPan,
            String itemDescription,
            String uomCode,
            BigDecimal returnQuantity,
            BigDecimal taxableAmount,
            BigDecimal exemptAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount,
            String reason,
            String status
    ) {}
}

