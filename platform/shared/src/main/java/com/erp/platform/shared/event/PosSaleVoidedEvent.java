package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Emitted when a completed POS transaction (not yet materialized into a
 * fiscal SalesInvoice) is voided, so the finance/accounting module can post
 * an equal-and-opposite General Ledger reversal voucher.
 */
public record PosSaleVoidedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        Long transactionId,
        String invoiceNumber,
        Long customerId,
        String customerName,
        String customerPan,
        String paymentMethod,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal taxableAmount,
        BigDecimal nonTaxableAmount,
        BigDecimal vatAmount,
        BigDecimal totalAmount,
        BigDecimal splitCashAmount,
        BigDecimal splitDigitalAmount,
        BigDecimal roundingAmount,
        LocalDate transactionDate,
        Instant voidedAt,
        String voidedBy,
        String voidReason
) {
    public LocalDate effectiveTransactionDate() {
        ZoneId nepal = ZoneId.of("Asia/Kathmandu");
        if (transactionDate != null) {
            return transactionDate;
        }
        if (voidedAt != null) {
            return voidedAt.atZone(nepal).toLocalDate();
        }
        return LocalDate.now(nepal);
    }
}
