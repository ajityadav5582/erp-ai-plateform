package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Emitted when a Supplier Payment is posted against purchase invoices.
 * Used by the finance/accounting module to debit Accounts Payable and credit Cash/Bank.
 */
public record SupplierPaymentPostedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        Long paymentId,
        String paymentNumber,
        Long supplierId,
        String supplierName,
        String supplierPan,
        String paymentMethod,
        BigDecimal paymentAmount,
        String bankAccountId,
        String chequeNumber,
        LocalDate paymentDate,
        Instant postedAt,
        String postedBy,
        List<SupplierPaymentAllocationDetail> allocations
) {
    /**
     * Backwards-compatible constructor for callers without branchId and fiscalYearId.
     */
    public SupplierPaymentPostedEvent(
            Long tenantId,
            Long companyId,
            Long paymentId,
            String paymentNumber,
            Long supplierId,
            String supplierName,
            String supplierPan,
            String paymentMethod,
            BigDecimal paymentAmount,
            String bankAccountId,
            String chequeNumber,
            LocalDate paymentDate,
            Instant postedAt,
            String postedBy,
            List<SupplierPaymentAllocationDetail> allocations
    ) {
        this(tenantId, companyId, null, null, paymentId, paymentNumber, supplierId, supplierName, supplierPan,
                paymentMethod, paymentAmount, bankAccountId, chequeNumber, paymentDate, postedAt, postedBy, allocations);
    }

    /**
     * Backwards-compatible constructor for callers without fiscalYearId.
     */
    public SupplierPaymentPostedEvent(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long paymentId,
            String paymentNumber,
            Long supplierId,
            String supplierName,
            String supplierPan,
            String paymentMethod,
            BigDecimal paymentAmount,
            String bankAccountId,
            String chequeNumber,
            LocalDate paymentDate,
            Instant postedAt,
            String postedBy,
            List<SupplierPaymentAllocationDetail> allocations
    ) {
        this(tenantId, companyId, branchId, null, paymentId, paymentNumber, supplierId, supplierName, supplierPan,
                paymentMethod, paymentAmount, bankAccountId, chequeNumber, paymentDate, postedAt, postedBy, allocations);
    }

    public record SupplierPaymentAllocationDetail(
            Long invoiceId,
            String invoiceNumber,
            BigDecimal allocatedAmount
    ) {}
}
