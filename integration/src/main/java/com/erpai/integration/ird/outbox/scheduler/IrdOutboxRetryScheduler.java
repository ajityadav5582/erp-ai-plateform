package com.erpai.integration.ird.outbox.scheduler;

import com.erpai.integration.ird.domain.CompanyIrdConfig;
import com.erpai.integration.ird.outbox.entity.IrdInvoiceType;
import com.erpai.integration.ird.outbox.entity.IrdSyncOutboxEntity;
import com.erpai.integration.ird.outbox.repository.IrdSyncOutboxRepository;
import com.erpai.integration.ird.outbox.service.IrdFiscalStatusCoordinator;
import com.erpai.integration.ird.port.FiscalBillCommand;
import com.erpai.integration.ird.port.FiscalCreditNoteCommand;
import com.erpai.integration.ird.port.IrdSyncResult;
import com.erpai.integration.ird.port.out.CompanyIrdConfigRepositoryPort;
import com.erpai.integration.ird.port.out.IrdFiscalSyncPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@EnableScheduling
public class IrdOutboxRetryScheduler {

    private final IrdSyncOutboxRepository outboxRepository;
    private final IrdFiscalSyncPort irdFiscalSyncPort;
    private final CompanyIrdConfigRepositoryPort companyIrdConfigRepositoryPort;
    private final ObjectMapper objectMapper;
    private final IrdFiscalStatusCoordinator fiscalStatusCoordinator;

    public IrdOutboxRetryScheduler(IrdSyncOutboxRepository outboxRepository,
                                   IrdFiscalSyncPort irdFiscalSyncPort,
                                   CompanyIrdConfigRepositoryPort companyIrdConfigRepositoryPort,
                                   ObjectMapper objectMapper,
                                   IrdFiscalStatusCoordinator fiscalStatusCoordinator) {
        this.outboxRepository = outboxRepository;
        this.irdFiscalSyncPort = irdFiscalSyncPort;
        this.companyIrdConfigRepositoryPort = companyIrdConfigRepositoryPort;
        this.objectMapper = objectMapper;
        this.fiscalStatusCoordinator = fiscalStatusCoordinator;
    }

    @Scheduled(fixedDelayString = "${erpai.ird.outbox.poll-interval-ms:60000}")
    @Transactional
    public void retryPendingOutboxRecords() {
        List<IrdSyncOutboxEntity> records = outboxRepository.fetchPendingRecordsForUpdate(Instant.now(), 50);

        for (IrdSyncOutboxEntity record : records) {
            try {
                Optional<CompanyIrdConfig> configOpt =
                        companyIrdConfigRepositoryPort.findByTenantIdAndCompanyId(record.getTenantId(), record.getCompanyId());

                if (configOpt.isPresent() && !configOpt.get().isCbmsActive()) {
                    outboxRepository.markSkipped(record.getId());
                    continue;
                }

                CompanyIrdConfig companyConfig = configOpt.orElse(null);
                boolean isCreditNote = record.getInvoiceType() == IrdInvoiceType.CREDIT_NOTE;

                IrdSyncResult result;
                if (isCreditNote) {
                    FiscalCreditNoteCommand command = objectMapper.readValue(record.getPayloadJson(), FiscalCreditNoteCommand.class);
                    command = command.withRealtime(false);
                    result = irdFiscalSyncPort.syncCreditNote(command, companyConfig);
                } else {
                    FiscalBillCommand command = objectMapper.readValue(record.getPayloadJson(), FiscalBillCommand.class);
                    command = command.withRealtime(false);
                    result = irdFiscalSyncPort.syncSalesBill(command, companyConfig);
                }
                int responseCode = (result != null) ? result.getStatusCode() : 0;

                boolean alreadyRegistered = responseCode == 101
                        || (result != null && result.getErrorMessage() != null
                        && result.getErrorMessage().toLowerCase().contains("already registered"));
                if ((result != null && result.isSuccess() && responseCode == 200) || alreadyRegistered) {
                    int code = alreadyRegistered ? (responseCode == 0 ? 101 : responseCode) : responseCode;
                    Instant now = Instant.now();
                    outboxRepository.markSynced(record.getId(), code, now);
                    fiscalStatusCoordinator.onSyncSucceeded(
                            record.getSourceModule(), record.getInvoiceType(), record.getSourceTransactionId(), now);
                } else {
                    String errorMessage = (result != null) ? result.getErrorMessage() : "IRD sync failed";
                    recordFailure(record, responseCode, errorMessage);
                }
            } catch (Exception ex) {
                log.error("Failed to process outbox record {}", record.getId(), ex);
                recordFailure(record, 0, ex.getMessage());
            }
        }
    }

    private void recordFailure(IrdSyncOutboxEntity record, int responseCode, String errorMessage) {
        int newRetryCount = record.getRetryCount() + 1;
        if (newRetryCount >= record.getMaxRetries()) {
            outboxRepository.markDeadLetter(record.getId(), responseCode, errorMessage);
            log.error("[IRD-ALERT] Invoice {} reached max retries. Manual auditor review required.",
                    record.getInvoiceNumber());
        } else {
            int delaySeconds = Math.min(3600, (int) Math.pow(2, newRetryCount) * 60);
            Instant nextRetryAt = Instant.now().plusSeconds(delaySeconds);
            outboxRepository.markFailed(record.getId(), responseCode, errorMessage, newRetryCount, nextRetryAt);
        }
    }
}
