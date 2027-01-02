package com.erp.business.pos.service.sequence;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.tenancy.BranchContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Service
public class FiscalSequenceService {

    private final FiscalBillSequenceRepository repository;
    private BusinessContextAccessor context;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    public FiscalSequenceService(FiscalBillSequenceRepository repository) {
        this(repository, null);
    }

    public FiscalSequenceService(FiscalBillSequenceRepository repository, BusinessContextAccessor context) {
        this.repository = repository;
        this.context = context;
    }

    @Autowired(required = false)
    public void setBusinessContextAccessor(BusinessContextAccessor context) {
        this.context = context;
    }

    /**
     * Prefer {@link #nextNumber(Long, Long, Long, Long, String, String)} with an explicit {@code branchId}.
     */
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
        long effectiveBranch = resolveBranchId(companyId, branchId);
        if (isPostgreSQL()) {
            try {
                return repository.allocateNext(tenantId, companyId, effectiveBranch, fiscalYearId, documentType, prefix);
            } catch (Exception ignored) {
                // Fall back to JPA sequence row lock
            }
        }
        FiscalBillSequenceEntity seq = repository
                .findForUpdate(tenantId, companyId, effectiveBranch, fiscalYearId, documentType)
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

    private long resolveBranchId(Long companyId, Long branchId) {
        if (context != null) {
            Long resolved = context.resolveSequenceBranchId(companyId, branchId, false);
            if (resolved != null && resolved > 0) {
                return resolved;
            }
            throw new IllegalStateException(
                    "Branch context is missing; cannot resolve fiscal bill sequence without a valid branch");
        }
        if (branchId != null && branchId > 0) {
            return branchId;
        }
        Long active = BranchContext.getBranchId();
        if (active != null && active > 0) {
            return active;
        }
        throw new IllegalStateException(
                "Branch context is missing; cannot resolve fiscal bill sequence without a valid branch");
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
