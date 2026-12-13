package com.erpai.integration.ird.monitor;

import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erpai.integration.ird.config.IntegrationAccessGuard;
import com.erpai.integration.ird.outbox.entity.IrdSyncOutboxEntity;
import com.erpai.integration.ird.outbox.entity.IrdSyncOutboxStatus;
import com.erpai.integration.ird.outbox.repository.IrdSyncOutboxRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class IrdSyncMonitorService {

    private final IrdSyncOutboxRepository repository;
    private final IntegrationAccessGuard accessGuard;

    public IrdSyncMonitorService(IrdSyncOutboxRepository repository, IntegrationAccessGuard accessGuard) {
        this.repository = repository;
        this.accessGuard = accessGuard;
    }

    @Transactional(readOnly = true)
    public SyncStatusDto status(Long tenantId, Long companyId) {
        long synced = repository.countByTenantIdAndCompanyIdAndSyncStatus(tenantId, companyId, IrdSyncOutboxStatus.SYNCED);
        long simulated = repository.countByTenantIdAndCompanyIdAndSyncStatus(tenantId, companyId, IrdSyncOutboxStatus.SIMULATED);
        long pending = repository.countByTenantIdAndCompanyIdAndSyncStatus(tenantId, companyId, IrdSyncOutboxStatus.PENDING);
        long failed = repository.countByTenantIdAndCompanyIdAndSyncStatus(tenantId, companyId, IrdSyncOutboxStatus.FAILED);
        long dead = repository.countByTenantIdAndCompanyIdAndSyncStatus(tenantId, companyId, IrdSyncOutboxStatus.DEAD_LETTER);
        Instant last = null;
        return new SyncStatusDto(synced, simulated, pending, failed, dead, last);
    }

    @Transactional(readOnly = true)
    public List<IrdSyncOutboxEntity> failures(Long tenantId, Long companyId) {
        return repository.findByTenantIdAndCompanyIdAndSyncStatusIn(
                tenantId,
                companyId,
                List.of(IrdSyncOutboxStatus.FAILED, IrdSyncOutboxStatus.DEAD_LETTER));
    }

    @Transactional
    public void retryNow(Long tenantId, UUID outboxId) {
        IrdSyncOutboxEntity entity = repository.findByIdAndTenantId(outboxId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("IRD outbox entry", outboxId));
        accessGuard.requireAuthorizedCompanyId(entity.getCompanyId());
        entity.setRetryCount(0);
        entity.setNextRetryAt(Instant.now());
        entity.setSyncStatus(IrdSyncOutboxStatus.PENDING);
        repository.save(entity);
    }

    @Transactional
    public void retryAllFailed(Long tenantId, Long companyId) {
        List<IrdSyncOutboxEntity> failed = failures(tenantId, companyId);
        for (IrdSyncOutboxEntity e : failed) {
            e.setRetryCount(0);
            e.setNextRetryAt(Instant.now());
            e.setSyncStatus(IrdSyncOutboxStatus.PENDING);
            repository.save(e);
        }
    }
}
