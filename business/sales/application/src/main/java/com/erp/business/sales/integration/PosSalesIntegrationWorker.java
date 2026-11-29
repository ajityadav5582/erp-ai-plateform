package com.erp.business.sales.integration;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Periodically polls and dispatches POS sales integration jobs.
 *
 * <p>Jobs are executed in discrete transaction boundaries via {@link PosSalesJobProcessor}
 * to prevent batch cascade rollbacks, lock starvation, and infinite failure loops.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PosSalesIntegrationWorker {

    private final PosSalesJobProcessor jobProcessor;

    @Scheduled(fixedDelayString = "${pos.integration.poll-interval-ms:5000}")
    public void processPending() {
        List<Long> leasedJobIds = jobProcessor.fetchAndLeasePendingJobs();
        for (Long jobId : leasedJobIds) {
            try {
                jobProcessor.processSingleJob(jobId);
            } catch (Exception ex) {
                jobProcessor.recordFailure(jobId, ex);
            }
        }
    }
}
