package com.erp.business.pos.service.sequence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Service
public class FiscalSequenceService {

    private final FiscalBillSequenceRepository repository;

    @PersistenceContext
    private EntityManager entityManager;

    public FiscalSequenceService(FiscalBillSequenceRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public String nextNumber(Long tenantId, Long companyId, Long fiscalYearId,
                             String documentType, String prefix) {
        Long effectiveFyId = fiscalYearId != null ? fiscalYearId : 0L;
        if (isPostgreSQL()) {
            try {
                return repository.allocateNext(tenantId, companyId, effectiveFyId, documentType, prefix);
            } catch (Exception ignored) {
                // Fall back to JPA sequence row lock
            }
        }
        FiscalBillSequenceEntity seq = repository
                .findForUpdate(tenantId, companyId, effectiveFyId, documentType)
                .orElseGet(() -> {
                    FiscalBillSequenceEntity created = new FiscalBillSequenceEntity();
                    created.setTenantId(tenantId);
                    created.setCompanyId(companyId);
                    created.setFiscalYearId(effectiveFyId);
                    created.setDocumentType(documentType);
                    created.setPrefix(prefix);
                    created.setCurrentValue(0L);
                    created.setUpdatedAt(OffsetDateTime.now());
                    return repository.save(created);
                });
        long next = (seq.getCurrentValue() != null ? seq.getCurrentValue() : 0L) + 1L;
        seq.setCurrentValue(next);
        seq.setUpdatedAt(OffsetDateTime.now());
        repository.save(seq);
        return String.format("%s%07d", prefix, next);
    }

    private boolean isPostgreSQL() {
        if (entityManager == null) {
            return false;
        }
        try {
            String dbName = entityManager.unwrap(org.hibernate.Session.class)
                    .doReturningWork(connection -> connection.getMetaData().getDatabaseProductName());
            return dbName != null && dbName.toLowerCase().contains("postgres");
        } catch (Exception e) {
            return false;
        }
    }
}
