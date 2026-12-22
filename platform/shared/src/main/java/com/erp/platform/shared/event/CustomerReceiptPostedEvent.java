package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Emitted when a Customer Receipt is posted with multi-invoice allocations and optional advances.
 * Used by the finance/accounting module to credit Accounts Receivable / Customer Advances and debit Bank/Cash.
 */
public record CustomerReceiptPostedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        Long receiptId,
        String receiptNumber,
        Long customerId,
        String customerName,
        String customerPan,
        String paymentMethod,
        BigDecimal receiptAmount,
        BigDecimal unallocatedAdvanceAmount,
        String reference,
        LocalDate receiptDate,
        Instant postedAt,
        String postedBy,
        List<CustomerReceiptAllocationDetail> allocations
) {
    public CustomerReceiptPostedEvent(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long receiptId,
            String receiptNumber,
            Long customerId,
            String customerName,
            String customerPan,
            String paymentMethod,
            BigDecimal receiptAmount,
            BigDecimal unallocatedAdvanceAmount,
            String reference,
            LocalDate receiptDate,
            Instant postedAt,
            String postedBy,
            List<CustomerReceiptAllocationDetail> allocations
    ) {
        this(tenantId, companyId, branchId, null, receiptId, receiptNumber, customerId, customerName, customerPan,
                paymentMethod, receiptAmount, unallocatedAdvanceAmount, reference, receiptDate, postedAt, postedBy, allocations);
    }

    /**
     * Backwards-compatible constructor for callers without branchId.
     */
    public CustomerReceiptPostedEvent(
            Long tenantId,
            Long companyId,
            Long receiptId,
            String receiptNumber,
            Long customerId,
            String customerName,
            String customerPan,
            String paymentMethod,
            BigDecimal receiptAmount,
            BigDecimal unallocatedAdvanceAmount,
            String reference,
            LocalDate receiptDate,
            Instant postedAt,
            String postedBy,
            List<CustomerReceiptAllocationDetail> allocations
    ) {
        this(tenantId, companyId, null, null, receiptId, receiptNumber, customerId, customerName, customerPan,
                paymentMethod, receiptAmount, unallocatedAdvanceAmount, reference, receiptDate, postedAt, postedBy, allocations);
    }

    public record CustomerReceiptAllocationDetail(
            Long invoiceId,
            String invoiceNumber,
            BigDecimal allocatedAmount
    ) {}
}
