package com.erp.business.pos.interfaces.integration;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Public POS integration contract consumed by the Sales module so Sales
 * never imports internal {@code business:pos:domain} entities or repositories.
 */
public interface PosSalesIntegrationPort {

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
