package com.erp.business.sales.integration;

import com.erp.business.pos.domain.PosSalesIntegrationJob;
import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.sales.invoice.SalesInvoiceService;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.dto.CreatePosInvoiceRequest;
import com.erp.business.sales.invoice.dto.InvoiceLineRequest;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Executes POS sales integration jobs in discrete transactions so that
 * an individual job failure does not roll back an entire batch or trigger
 * infinite scheduler loops.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PosSalesJobProcessor {

    private final SalesPosSalesIntegrationJobRepository jobRepository;
    private final SalesPosTransactionRepository transactionRepository;
    private final SalesInvoiceService salesInvoiceService;

    private static final int MAX_ATTEMPTS = 5;
    private static final long LEASE_SECONDS = 60;

    /**
     * Finds pending jobs and leases them in a dedicated short transaction,
     * releasing the database row lock immediately.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<Long> fetchAndLeasePendingJobs() {
        List<PosSalesIntegrationJob> jobs = jobRepository.findPendingForUpdate("PENDING", Instant.now());
        List<Long> leasedIds = new ArrayList<>();
        Instant leaseExpiry = Instant.now().plusSeconds(LEASE_SECONDS);

        for (PosSalesIntegrationJob job : jobs) {
            if (job.getAttemptCount() >= MAX_ATTEMPTS) {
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

    /**
     * Processes a single leased job in its own isolated transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void processSingleJob(Long jobId) {
        PosSalesIntegrationJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalStateException("Integration job not found: " + jobId));

        try {
            PosTransaction tx = transactionRepository
                    .findByTenantIdAndCompanyIdAndId(job.getTenantId(), job.getCompanyId(), job.getPosTransactionId())
                    .orElseThrow(() -> new IllegalStateException("POS transaction not found: " + job.getPosTransactionId()));

            TenantContext.setTenantId(String.valueOf(job.getTenantId()));
            RequestContext.setTenantId(String.valueOf(job.getTenantId()));
            RequestContext.setCompanyId(String.valueOf(job.getCompanyId()));
            if (tx.getFiscalYearId() != null) {
                RequestContext.setFiscalYearId(String.valueOf(tx.getFiscalYearId()));
            }
            if (tx.getCashierId() != null) {
                RequestContext.setUserId(tx.getCashierId());
            }

            List<InvoiceLineRequest> lines = tx.getLines().stream()
                    .map(l -> new InvoiceLineRequest(
                            l.getItemId(),
                            l.getUomCode(),
                            l.getQuantity(),
                            l.getUnitPrice(),
                            l.getDiscountPercentage(),
                            VatType.valueOf(l.getVatType().name()),
                            l.getVatRate(),
                            l.getDescription()))
                    .toList();

            CreatePosInvoiceRequest request = new CreatePosInvoiceRequest(
                    tx.getId(),
                    tx.getCustomerId(),
                    tx.getCustomerCode(),
                    tx.getCustomerName(),
                    tx.getCustomerPanNumber(),
                    tx.getTransactionDate(),
                    tx.getNotes(),
                    lines,
                    tx.getDiscountAmount(),
                    tx.getServiceChargeAmount(),
                    tx.getDeliveryCharge(),
                    tx.getBranchId());

            salesInvoiceService.createPosInvoice(job.getTenantId(), job.getCompanyId(), request);

            job.markCompleted();
            job.setLeaseExpiresAt(null);
            jobRepository.save(job);
        } finally {
            TenantContext.clear();
            RequestContext.clear();
        }
    }

    /**
     * Records an isolated failure for a specific job without affecting others.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Long jobId, Exception ex) {
        try {
            jobRepository.findById(jobId).ifPresent(job -> {
                long backoff = Math.min(3600, 60L * (1L << Math.min(job.getAttemptCount(), 6)));
                Instant nextRetry = Instant.now().plusSeconds(backoff);
                job.markPending(ex.getMessage(), nextRetry);
                job.setLeaseExpiresAt(null);
                jobRepository.save(job);
                log.warn("POS sales integration job {} failed (attempt {}): {}",
                        job.getId(), job.getAttemptCount(), ex.getMessage());
            });
        } catch (Exception persistenceEx) {
            log.error("Failed to record failure for job {}: {}", jobId, persistenceEx.getMessage(), persistenceEx);
        }
    }
}

