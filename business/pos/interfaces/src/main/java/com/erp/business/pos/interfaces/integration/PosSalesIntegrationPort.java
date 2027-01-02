package com.erp.business.pos.interfaces.integration;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Public POS integration contract consumed by the Sales module so Sales
 * never imports internal {@code business:pos:domain} entities or repositories.
 */
public interface PosSalesIntegrationPort {

    /**
     * Minimal checkout tender snapshot from POS for accurate Customer Statement
     * synthesis (without inferring immediate cash payment from {@code SalesInvoice.paidAmount}).
     */
    record PosCheckoutTenderSnapshot(
            Long transactionId,
            String transactionNumber,
            String paymentMethod,
            BigDecimal totalAmount,
            BigDecimal splitCashAmount,
            BigDecimal splitDigitalAmount
    ) {}

    /**
     * Loads checkout tender metadata for the given POS transaction IDs scoped by
     * tenant and company.
     */
    default Map<Long, PosCheckoutTenderSnapshot> loadCheckoutTenders(
            Long tenantId, Long companyId, Collection<Long> transactionIds) {
        return Map.of();
    }

    /**
     * Completed POS transaction snapshot for customer AR fallback synthesis when
     * the asynchronous SalesInvoice materialization job has not completed yet.
     */
    record PosUninvoicedCustomerTransactionSnapshot(
            Long transactionId,
            String transactionNumber,
            Long branchId,
            LocalDate transactionDate,
            String paymentMethod,
            BigDecimal totalAmount,
            BigDecimal splitCashAmount,
            BigDecimal splitDigitalAmount,
            String notes
    ) {}

    /**
     * Loads completed, non-voided POS transactions for the given customer whose
     * IDs are not already materialized in {@code sales_invoices.pos_transaction_id}.
     */
    default List<PosUninvoicedCustomerTransactionSnapshot> loadUninvoicedCustomerTransactions(
            Long tenantId,
            Long companyId,
            Long customerId,
            Long branchId,
            Collection<Long> invoicedPosTransactionIds) {
        return List.of();
    }

    /**
     * Aggregated VAT-201 register figures for completed POS transactions that have not
     * yet been materialized into {@code sales_invoices}.
     */
    record PosSalesRegisterTotals(
            BigDecimal taxableSales,
            BigDecimal exemptSales,
            BigDecimal zeroRatedSales,
            BigDecimal outputVat,
            long transactionCount
    ) {
        public static final PosSalesRegisterTotals ZERO = new PosSalesRegisterTotals(
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0L);
    }

    /**
     * Sums taxable, exempt, zero-rated, output VAT and count across completed
     * {@code pos_transactions} in the requested date range and branch scope that are
     * not already linked via {@code sales_invoices.pos_transaction_id}.
     */
    default PosSalesRegisterTotals sumUninvoicedCompletedRegister(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            LocalDate from,
            LocalDate to,
            Long branchId,
            boolean includeNullBranchForHeadOffice) {
        return PosSalesRegisterTotals.ZERO;
    }

    /**
     * Leases up to a batch of pending integration jobs for asynchronous Sales processing.
     */
    List<Long> fetchAndLeasePendingJobs(int maxAttempts, Instant leaseExpiry);

    /**
     * Loads the job and associated POS transaction snapshot for invoice creation.
     */
    Optional<PosPendingSaleIntegrationJob> loadJobForProcessing(Long jobId);

    /**
     * Marks a job completed and clears its active lease.
     */
    void markJobCompleted(Long jobId);

    /**
     * Schedules a failed job for future retry with backoff.
     */
    void markJobFailedForRetry(Long jobId, String errorMessage, Instant nextRetryAt);
}
