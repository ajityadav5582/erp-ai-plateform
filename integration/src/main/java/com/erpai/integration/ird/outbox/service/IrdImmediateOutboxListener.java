package com.erpai.integration.ird.outbox.service;

import com.erpai.integration.ird.domain.CompanyIrdConfig;
import com.erpai.integration.ird.outbox.entity.IrdInvoiceType;
import com.erpai.integration.ird.outbox.entity.IrdSyncOutboxEntity;
import com.erpai.integration.ird.outbox.entity.IrdSyncOutboxStatus;
import com.erpai.integration.ird.outbox.repository.IrdSyncOutboxRepository;
import com.erpai.integration.ird.port.IrdSyncResult;
import com.erpai.integration.ird.port.out.CompanyIrdConfigRepositoryPort;
import com.erpai.integration.ird.port.out.IrdFiscalSyncPort;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.Optional;

@Component
public class IrdImmediateOutboxListener {

    private final CompanyIrdConfigRepositoryPort companyIrdConfigRepositoryPort;
    private final IrdFiscalSyncPort irdFiscalSyncPort;
    private final IrdSyncOutboxRepository repository;
    private final IrdFiscalStatusCoordinator fiscalStatusCoordinator;

    public IrdImmediateOutboxListener(CompanyIrdConfigRepositoryPort companyIrdConfigRepositoryPort,
                                      IrdFiscalSyncPort irdFiscalSyncPort,
                                      IrdSyncOutboxRepository repository,
                                      IrdFiscalStatusCoordinator fiscalStatusCoordinator) {
        this.companyIrdConfigRepositoryPort = companyIrdConfigRepositoryPort;
        this.irdFiscalSyncPort = irdFiscalSyncPort;
        this.repository = repository;
        this.fiscalStatusCoordinator = fiscalStatusCoordinator;
    }

    @Async("irdVirtualThreadExecutor")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onFiscalBillCommitted(FiscalBillCommittedEvent event) {
        Optional<CompanyIrdConfig> configOpt =
                companyIrdConfigRepositoryPort.findByTenantIdAndCompanyId(event.tenantId(), event.companyId());

        if (configOpt.isEmpty() || !configOpt.get().isCbmsActive()) {
            repository.findById(event.outboxId()).ifPresent(entity -> {
                entity.setSyncStatus(IrdSyncOutboxStatus.SKIPPED);
                repository.save(entity);
            });
            return;
        }

        boolean isCreditNote = event.invoiceType() == IrdInvoiceType.CREDIT_NOTE
                || event.creditNoteCommand() != null;
        IrdInvoiceType resolvedType = isCreditNote ? IrdInvoiceType.CREDIT_NOTE : IrdInvoiceType.SALES_BILL;

        try {
            IrdSyncResult result = isCreditNote
                    ? irdFiscalSyncPort.syncCreditNote(event.creditNoteCommand().withRealtime(true), configOpt.get())
                    : irdFiscalSyncPort.syncSalesBill(event.billCommand().withRealtime(true), configOpt.get());
            int responseCode = (result != null) ? result.getStatusCode() : 0;

            if (result != null && result.isSuccess() && responseCode == 200) {
                Instant now = Instant.now();
                if (result.isSimulated()) {
                    repository.markSimulated(event.outboxId(), responseCode, now);
                } else {
                    repository.markSynced(event.outboxId(), responseCode, now);
                }
                fiscalStatusCoordinator.onSyncSucceeded(
                        event.sourceModule(), resolvedType, event.sourceTransactionId(), now);
                return;
            }

            String errorMessage = (result != null) ? result.getErrorMessage() : "IRD sync failed";
            boolean alreadyRegistered = responseCode == 101
                    || (errorMessage != null && errorMessage.toLowerCase().contains("already registered"));
            if (alreadyRegistered) {
                Instant now = Instant.now();
                repository.markSynced(event.outboxId(), responseCode == 0 ? 101 : responseCode, now);
                fiscalStatusCoordinator.onSyncSucceeded(
                        event.sourceModule(), resolvedType, event.sourceTransactionId(), now);
            } else {
                markFailedAndNotify(event, resolvedType, responseCode, errorMessage);
            }
        } catch (Exception ex) {
            markFailedAndNotify(event, resolvedType, 0, ex.getMessage());
        }
    }

    private void markFailedAndNotify(FiscalBillCommittedEvent event,
                                     IrdInvoiceType resolvedType,
                                     int responseCode,
                                     String errorMessage) {
        IrdSyncOutboxEntity existing = repository.findById(event.outboxId()).orElse(null);
        int retryCount = (existing != null) ? existing.getRetryCount() + 1 : 1;
        Instant nextRetryAt = Instant.now().plusSeconds(60);
        repository.markFailed(event.outboxId(), responseCode, errorMessage, retryCount, nextRetryAt);
        fiscalStatusCoordinator.onSyncFailed(event.sourceModule(), resolvedType, event.sourceTransactionId());
    }
}
