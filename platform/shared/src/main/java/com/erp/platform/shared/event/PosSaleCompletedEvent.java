package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Emitted when a POS retail checkout transaction completes.
 * Used by the finance/accounting module to post cash/receivable and sales revenue journal vouchers.
 */
public record PosSaleCompletedEvent(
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
        BigDecimal tenderedAmount,
        BigDecimal changeAmount,
        BigDecimal splitCashAmount,
        BigDecimal splitDigitalAmount,
        LocalDate transactionDate,
        Instant completedAt,
        String cashierId,
        List<PosSaleItemLine> items,
        BigDecimal roundingAmount
) {
    /**
     * Backwards-compatible constructor for callers without roundingAmount.
     */
    public PosSaleCompletedEvent(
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
            BigDecimal tenderedAmount,
            BigDecimal changeAmount,
            BigDecimal splitCashAmount,
            BigDecimal splitDigitalAmount,
            LocalDate transactionDate,
            Instant completedAt,
            String cashierId,
            List<PosSaleItemLine> items
    ) {
        this(tenantId, companyId, branchId, fiscalYearId, transactionId, invoiceNumber, customerId,
                customerName, customerPan, paymentMethod, subtotal, discountAmount,
                taxableAmount, nonTaxableAmount, vatAmount, totalAmount, tenderedAmount,
                changeAmount, splitCashAmount, splitDigitalAmount, transactionDate, completedAt,
                cashierId, items, BigDecimal.ZERO);
    }

    /**
     * Backwards-compatible constructor for callers with branchId + split amounts, without fiscalYearId/transactionDate.
     */
    public PosSaleCompletedEvent(
            Long tenantId,
            Long companyId,
            Long branchId,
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
            BigDecimal tenderedAmount,
            BigDecimal changeAmount,
            BigDecimal splitCashAmount,
            BigDecimal splitDigitalAmount,
            Instant completedAt,
            String cashierId,
            List<PosSaleItemLine> items
    ) {
        this(tenantId, companyId, branchId, null, transactionId, invoiceNumber, customerId,
                customerName, customerPan, paymentMethod, subtotal, discountAmount,
                taxableAmount, nonTaxableAmount, vatAmount, totalAmount, tenderedAmount,
                changeAmount, splitCashAmount, splitDigitalAmount, null, completedAt, cashierId, items);
    }

    /**
     * Backwards-compatible constructor for existing callers without branchId and split tender amounts.
     */
    public PosSaleCompletedEvent(
            Long tenantId,
            Long companyId,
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
            BigDecimal tenderedAmount,
            BigDecimal changeAmount,
            Instant completedAt,
            String cashierId,
            List<PosSaleItemLine> items
    ) {
        this(tenantId, companyId, null, null, transactionId, invoiceNumber, customerId,
                customerName, customerPan, paymentMethod, subtotal, discountAmount,
                taxableAmount, nonTaxableAmount, vatAmount, totalAmount, tenderedAmount,
                changeAmount, null, null, null, completedAt, cashierId, items);
    }

    public LocalDate effectiveTransactionDate() {
        ZoneId nepal = ZoneId.of("Asia/Kathmandu");
        if (transactionDate != null) {
            return transactionDate;
        }
        if (completedAt != null) {
            return completedAt.atZone(nepal).toLocalDate();
        }
        return LocalDate.now(nepal);
    }

    public record PosSaleItemLine(
            Long itemId,
            String itemSku,
            String itemName,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal taxRate,
            BigDecimal taxAmount,
            BigDecimal lineTotal
    ) {}
}
