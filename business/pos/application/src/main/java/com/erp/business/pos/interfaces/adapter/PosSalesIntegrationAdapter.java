package com.erp.business.pos.interfaces.adapter;

import com.erp.business.pos.domain.PosSalesIntegrationJob;
import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.domain.PosTransactionStatus;
import com.erp.business.pos.integration.PosSalesIntegrationJobRepository;
import com.erp.business.pos.interfaces.integration.PosPendingSaleIntegrationJob;
import com.erp.business.pos.interfaces.integration.PosSaleLineSnapshot;
import com.erp.business.pos.interfaces.integration.PosSalesIntegrationPort;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Adapter implementing {@link PosSalesIntegrationPort} inside {@code business:pos:application}
 * so the Sales module consumes immutable snapshots rather than POS domain entities.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PosSalesIntegrationAdapter implements PosSalesIntegrationPort {

    private final PosSalesIntegrationJobRepository jobRepository;
    private final PosTransactionRepository transactionRepository;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<Long> fetchAndLeasePendingJobs(int maxAttempts, Instant leaseExpiry) {
        List<PosSalesIntegrationJob> jobs = jobRepository.findPendingForUpdate("PENDING", Instant.now());
        List<Long> leasedIds = new ArrayList<>();

        for (PosSalesIntegrationJob job : jobs) {
            if (job.getAttemptCount() >= maxAttempts) {
                job.markFailed("Max retry attempts exceeded");
                jobRepository.save(job);
                log.error("POS sales integration job {} permanently failed", job.getId());
                continue;
            }
            job.markInProgress(leaseExpiry);
            jobRepository.save(job);
            leasedIds.add(job.getId());
        }
        return leasedIds;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PosPendingSaleIntegrationJob> loadJobForProcessing(Long jobId) {
        PosSalesIntegrationJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalStateException("Integration job not found: " + jobId));
        if ("CANCELLED".equalsIgnoreCase(job.getStatus())) {
            log.debug("Skipping cancelled POS integration job {}", job.getId());
            return Optional.empty();
        }

        PosTransaction tx = transactionRepository
                .findByTenantIdAndCompanyIdAndId(job.getTenantId(), job.getCompanyId(), job.getPosTransactionId())
                .orElseThrow(() -> new IllegalStateException(
                        "POS transaction not found: " + job.getPosTransactionId()));
        if (tx.getStatus() == PosTransactionStatus.VOIDED) {
            log.debug("Skipping POS integration job {} because transaction {} is VOIDED",
                    job.getId(), tx.getId());
            return Optional.empty();
        }

        List<PosSaleLineSnapshot> lines = tx.getLines().stream()
                .map(line -> new PosSaleLineSnapshot(
                        line.getItemId(),
                        line.getUomCode(),
                        line.getQuantity(),
                        line.getUnitPrice(),
                        line.getDiscountPercentage(),
                        line.getVatType().name(),
                        line.getVatRate(),
                        line.getDescription()))
                .toList();

        return Optional.of(new PosPendingSaleIntegrationJob(
                job.getId(),
                job.getTenantId(),
                job.getCompanyId(),
                job.getPosTransactionId(),
                tx.getFiscalYearId(),
                tx.getCashierId(),
                tx.getBranchId(),
                tx.getCustomerId(),
                tx.getCustomerCode(),
                tx.getCustomerName(),
                tx.getCustomerPanNumber(),
                tx.getTransactionDate(),
                tx.getNotes(),
                tx.getDiscountAmount(),
                tx.getServiceChargeAmount(),
                tx.getDeliveryCharge(),
                lines,
                tx.getPaymentMethod() != null ? tx.getPaymentMethod().name() : null,
                tx.getSplitCashAmount(),
                tx.getSplitDigitalAmount(),
                tx.getInvoiceType() != null ? tx.getInvoiceType().name() : null));
    }

    @Override
    @Transactional
    public void markJobCompleted(Long jobId) {
        PosSalesIntegrationJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalStateException("Integration job not found: " + jobId));
        if ("CANCELLED".equalsIgnoreCase(job.getStatus())) {
            log.debug("Skipping completion update for cancelled POS integration job {}", job.getId());
            return;
        }
        job.markCompleted();
        job.setLeaseExpiresAt(null);
        jobRepository.save(job);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markJobFailedForRetry(Long jobId, String errorMessage, Instant nextRetryAt) {
        jobRepository.findById(jobId).ifPresent(job -> {
            if ("CANCELLED".equalsIgnoreCase(job.getStatus())) {
                log.debug("Skipping failure retry update for cancelled POS integration job {}", job.getId());
                return;
            }
            job.markPending(errorMessage, nextRetryAt);
            job.setLeaseExpiresAt(null);
            jobRepository.save(job);
            log.warn("POS sales integration job {} failed (attempt {}): {}",
                    job.getId(), job.getAttemptCount(), errorMessage);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, PosCheckoutTenderSnapshot> loadCheckoutTenders(
            Long tenantId, Long companyId, Collection<Long> transactionIds) {
        if (tenantId == null || companyId == null || transactionIds == null || transactionIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, PosCheckoutTenderSnapshot> result = new HashMap<>();
        for (PosTransaction tx : transactionRepository.findAllById(transactionIds)) {
            if (!tenantId.equals(tx.getTenantId()) || !companyId.equals(tx.getCompanyId())) {
                continue;
            }
            if (tx.getStatus() == PosTransactionStatus.VOIDED) {
                continue;
            }
            result.put(tx.getId(), new PosCheckoutTenderSnapshot(
                    tx.getId(),
                    tx.getTransactionNumber(),
                    tx.getPaymentMethod() != null ? tx.getPaymentMethod().name() : null,
                    tx.getTotalAmount(),
                    tx.getSplitCashAmount(),
                    tx.getSplitDigitalAmount()
            ));
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PosUninvoicedCustomerTransactionSnapshot> loadUninvoicedCustomerTransactions(
            Long tenantId,
            Long companyId,
            Long customerId,
            Long branchId,
            Collection<Long> invoicedPosTransactionIds) {
        if (tenantId == null || companyId == null || customerId == null) {
            return List.of();
        }
        java.util.Set<Long> excludedIds = invoicedPosTransactionIds != null
                ? new java.util.HashSet<>(invoicedPosTransactionIds)
                : java.util.Set.of();

        return transactionRepository.findCompletedByCustomer(tenantId, companyId, customerId, branchId)
                .stream()
                .filter(tx -> tx.getId() != null && !excludedIds.contains(tx.getId()))
                .map(tx -> new PosUninvoicedCustomerTransactionSnapshot(
                        tx.getId(),
                        tx.getTransactionNumber(),
                        tx.getBranchId(),
                        tx.getTransactionDate(),
                        tx.getPaymentMethod() != null ? tx.getPaymentMethod().name() : null,
                        tx.getTotalAmount(),
                        tx.getSplitCashAmount(),
                        tx.getSplitDigitalAmount(),
                        tx.getNotes()
                ))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PosSalesRegisterTotals sumUninvoicedCompletedRegister(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            LocalDate from,
            LocalDate to,
            Long branchId,
            boolean includeNullBranchForHeadOffice) {
        if (tenantId == null || companyId == null || from == null || to == null) {
            return PosSalesRegisterTotals.ZERO;
        }
        Object[] row = transactionRepository.sumUninvoicedCompletedRegister(
                tenantId, companyId, fiscalYearId, from, to, branchId, includeNullBranchForHeadOffice);
        if (row != null && row.length == 1 && row[0] instanceof Object[] nested) {
            row = nested;
        }
        if (row == null) {
            return PosSalesRegisterTotals.ZERO;
        }
        return new PosSalesRegisterTotals(
                decimalAt(row, 0),
                decimalAt(row, 1),
                decimalAt(row, 2),
                decimalAt(row, 3),
                countAt(row, 4)
        );
    }

    private static BigDecimal decimalAt(Object[] row, int index) {
        if (row == null || index >= row.length || row[index] == null) {
            return BigDecimal.ZERO;
        }
        Object value = row[index];
        return value instanceof BigDecimal bd ? bd
                : value instanceof Number n ? new BigDecimal(n.toString()) : BigDecimal.ZERO;
    }

    private static long countAt(Object[] row, int index) {
        return row == null || index >= row.length || !(row[index] instanceof Number n) ? 0L : n.longValue();
    }
}
