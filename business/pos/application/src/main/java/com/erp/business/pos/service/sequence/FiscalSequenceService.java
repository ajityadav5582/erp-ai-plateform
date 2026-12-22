package com.erp.business.pos.service.sequence;

import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.tenancy.BranchContext;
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
        return nextNumber(tenantId, companyId, BranchContext.getBranchId(), fiscalYearId, documentType, prefix);
    }

    @Transactional
    public String nextNumber(Long tenantId, Long companyId, Long branchId, Long fiscalYearId,
                             String documentType, String prefix) {
        if (fiscalYearId == null || fiscalYearId <= 0) {
            throw FiscalYearOperationException.missingContext();
        }
        long effectiveBranch = (branchId != null && branchId > 0) ? branchId : 0L;
        if (isPostgreSQL()) {
            try {
                return repository.allocateNext(tenantId, companyId, effectiveBranch, fiscalYearId, documentType, prefix);
            } catch (Exception ignored) {
                // Fall back to JPA sequence row lock
            }
        }
        FiscalBillSequenceEntity seq = (effectiveBranch > 0
                ? repository.findForUpdate(tenantId, companyId, effectiveBranch, fiscalYearId, documentType)
                : repository.findForUpdate(tenantId, companyId, fiscalYearId, documentType))
                .orElseGet(() -> {
                    FiscalBillSequenceEntity created = new FiscalBillSequenceEntity();
                    created.setTenantId(tenantId);
                    created.setCompanyId(companyId);
                    created.setBranchId(effectiveBranch);
                    created.setFiscalYearId(fiscalYearId);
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
