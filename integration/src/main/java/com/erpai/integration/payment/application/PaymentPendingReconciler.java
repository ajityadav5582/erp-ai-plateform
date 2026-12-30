package com.erpai.integration.payment.application;

import com.erp.platform.common.exception.ConflictException;
import com.erpai.integration.payment.adapter.out.persistence.PaymentTransactionRepository;
import com.erpai.integration.payment.domain.PaymentTransaction;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;

/**
 * Periodically reconciles stale {@code INITIATED} and {@code PENDING} dynamic-gateway payment intents.
 * Acquires a short {@code FOR UPDATE SKIP LOCKED} batch lock only while selecting candidate rows, then
 * releases the DB lock before invoking external payment gateways one-by-one.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "erpai.payment.reconciler.enabled", havingValue = "true", matchIfMissing = true)
public class PaymentPendingReconciler {

    static final int BATCH_SIZE = 50;
    static final long STALE_CUTOFF_SECONDS = 120L;
    static final long EXPIRY_GRACE_SECONDS = 120L;

    private final PaymentTransactionRepository transactionRepository;
    private final PaymentOrchestrationService orchestrationService;

    private TransactionTemplate shortLockTxTemplate;

    public PaymentPendingReconciler(
            PaymentTransactionRepository transactionRepository,
            PaymentOrchestrationService orchestrationService) {
        this.transactionRepository = transactionRepository;
        this.orchestrationService = orchestrationService;
    }

    @Autowired(required = false)
    public void setTransactionManager(PlatformTransactionManager transactionManager) {
        if (transactionManager != null) {
            TransactionTemplate tpl = new TransactionTemplate(transactionManager);
            tpl.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            this.shortLockTxTemplate = tpl;
        }
    }

    @Scheduled(fixedDelayString = "${erpai.payment.reconciler.poll-interval-ms:60000}")
    public void reconcilePendingTransactions() {
        Instant cutoff = Instant.now().minusSeconds(STALE_CUTOFF_SECONDS);
        List<PaymentTransaction> batch = fetchBatchInShortTransaction(cutoff);
        if (batch == null || batch.isEmpty()) {
            return;
        }

        for (PaymentTransaction tx : batch) {
            try {
                orchestrationService.recheckPayment(
                        tx.getTenantId(),
                        tx.getCompanyId(),
                        tx.getInternalRef(),
                        "RECONCILER");
            } catch (Exception ex) {
                log.warn("Payment reconciliation failed for {} (provider={}): {}",
                        tx.getInternalRef(), tx.getProvider(), ex.getMessage());
                if (!(ex instanceof ConflictException) && isPastExpiryGrace(tx, Instant.now())) {
                    try {
                        orchestrationService.expireIfPastGrace(
                                tx.getTenantId(), tx.getCompanyId(), tx.getInternalRef());
                    } catch (Exception expireEx) {
                        log.warn("Failed to expire stale payment {}: {}",
                                tx.getInternalRef(), expireEx.getMessage());
                    }
                }
            }
        }
    }

    private List<PaymentTransaction> fetchBatchInShortTransaction(Instant cutoff) {
        if (shortLockTxTemplate != null) {
            return shortLockTxTemplate.execute(
                    status -> transactionRepository.fetchPendingDynamicForReconciliation(cutoff, BATCH_SIZE));
        }
        return transactionRepository.fetchPendingDynamicForReconciliation(cutoff, BATCH_SIZE);
    }

    private static boolean isPastExpiryGrace(PaymentTransaction tx, Instant now) {
        return tx.getExpiresAt() != null
                && now.isAfter(tx.getExpiresAt().plusSeconds(EXPIRY_GRACE_SECONDS));
    }
}
