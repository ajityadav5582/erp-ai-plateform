package com.erp.business.sales.shared.numbering;

import com.erp.business.sales.shared.domain.DocumentSequence;
import com.erp.business.sales.shared.infrastructure.persistence.SalesDocumentSequenceRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service("salesDocumentNumberService")
public class SalesDocumentNumberService {

    private static final int DEFAULT_WIDTH = 6;

    private final SalesDocumentSequenceRepository sequenceRepository;
    private BusinessContextAccessor context;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    public SalesDocumentNumberService(SalesDocumentSequenceRepository sequenceRepository) {
        this(sequenceRepository, null);
    }

    public SalesDocumentNumberService(
            SalesDocumentSequenceRepository sequenceRepository,
            BusinessContextAccessor context) {
        this.sequenceRepository = sequenceRepository;
        this.context = context;
    }

    @Autowired(required = false)
    public void setBusinessContextAccessor(BusinessContextAccessor context) {
        this.context = context;
    }

    /**
     * @deprecated Pass {@code branchId} explicitly via
     * {@link #nextNumber(Long, Long, Long, String, String, String)}.
     */
    @Deprecated
    @Transactional
    public String nextNumber(Long tenantId, Long companyId, String documentType,
                             String periodKey, String prefix) {
        return nextNumber(tenantId, companyId, BranchContext.getBranchId(), documentType, periodKey, prefix, DEFAULT_WIDTH);
    }

    @Transactional
    public String nextNumber(Long tenantId, Long companyId, Long branchId, String documentType,
                             String periodKey, String prefix) {
        return nextNumber(tenantId, companyId, branchId, documentType, periodKey, prefix, DEFAULT_WIDTH);
    }

    /**
     * @deprecated Pass {@code branchId} explicitly via
     * {@link #nextNumber(Long, Long, Long, String, String, String, int)}.
     */
    @Deprecated
    @Transactional
    public String nextNumber(Long tenantId, Long companyId, String documentType,
                             String periodKey, String prefix, int width) {
        return nextNumber(tenantId, companyId, BranchContext.getBranchId(), documentType, periodKey, prefix, width);
    }

    @Transactional
    public String nextNumber(Long tenantId, Long companyId, Long branchId, String documentType,
                             String periodKey, String prefix, int width) {
        Long allocated = allocate(tenantId, companyId, branchId, documentType, periodKey);
        return DocumentSequence.format(allocated, prefix, width);
    }

    /**
     * @deprecated Pass {@code branchId} explicitly via
     * {@link #nextFormattedNumber(Long, Long, Long, String, String, String, String, String, int)}.
     */
    @Deprecated
    @Transactional
    public String nextFormattedNumber(Long tenantId, Long companyId, String documentType,
                                      String periodKey, String prefix, String branchCode,
                                      String fiscalYearCode, int width) {
        return nextFormattedNumber(tenantId, companyId, BranchContext.getBranchId(),
                documentType, periodKey, prefix, branchCode, fiscalYearCode, width);
    }

    @Transactional
    public String nextFormattedNumber(Long tenantId, Long companyId, Long branchId, String documentType,
                                      String periodKey, String prefix, String branchCode,
                                      String fiscalYearCode, int width) {
        Long allocated = allocate(tenantId, companyId, branchId, documentType, periodKey);
        String bCode = (branchCode != null && !branchCode.isBlank()) ? branchCode.trim().toUpperCase() : "HO";
        String fyCode = (fiscalYearCode != null && !fiscalYearCode.isBlank()) ? fiscalYearCode.trim() : "";
        return fyCode.isEmpty()
                ? String.format("%s%0" + Math.max(width, 1) + "d-%s", prefix, allocated, bCode)
                : String.format("%s%0" + Math.max(width, 1) + "d-%s-%s", prefix, allocated, bCode, fyCode);
    }

    /**
     * @deprecated Pass {@code branchId} explicitly via
     * {@link #peekNextFormattedNumber(Long, Long, Long, String, String, String, String, String, int)}.
     */
    @Deprecated
    @Transactional(readOnly = true)
    public String peekNextFormattedNumber(Long tenantId, Long companyId, String documentType,
                                          String periodKey, String prefix, String branchCode,
                                          String fiscalYearCode, int width) {
        return peekNextFormattedNumber(tenantId, companyId, BranchContext.getBranchId(),
                documentType, periodKey, prefix, branchCode, fiscalYearCode, width);
    }

    @Transactional(readOnly = true)
    public String peekNextFormattedNumber(Long tenantId, Long companyId, Long branchId, String documentType,
                                          String periodKey, String prefix, String branchCode,
                                          String fiscalYearCode, int width) {
        long effectiveBranch = resolveBranchId(companyId, branchId);
        long allocated = sequenceRepository
                .findByTenantIdAndCompanyIdAndBranchIdAndDocumentTypeAndPeriodKey(
                        tenantId, companyId, effectiveBranch, documentType, periodKey)
                .map(s -> s.getCurrentValue() + 1)
                .orElse(1L);
        String bCode = (branchCode != null && !branchCode.isBlank()) ? branchCode.trim().toUpperCase() : "HO";
        String fyCode = (fiscalYearCode != null && !fiscalYearCode.isBlank()) ? fiscalYearCode.trim() : "";
        return fyCode.isEmpty()
                ? String.format("%s%0" + Math.max(width, 1) + "d-%s", prefix, allocated, bCode)
                : String.format("%s%0" + Math.max(width, 1) + "d-%s-%s", prefix, allocated, bCode, fyCode);
    }

    /**
     * @deprecated Pass {@code branchId} explicitly.
     */
    @Deprecated
    @Transactional(readOnly = true)
    public String peekNextNumber(Long tenantId, Long companyId, String documentType,
                                 String periodKey, String prefix, int width) {
        long effectiveBranch = resolveBranchId(companyId, BranchContext.getBranchId());
        long allocated = sequenceRepository
                .findByTenantIdAndCompanyIdAndBranchIdAndDocumentTypeAndPeriodKey(
                        tenantId, companyId, effectiveBranch, documentType, periodKey)
                .map(s -> s.getCurrentValue() + 1)
                .orElse(1L);
        return DocumentSequence.format(allocated, prefix, width);
    }

    private Long allocate(Long tenantId, Long companyId, Long branchId, String documentType, String periodKey) {
        long effectiveBranch = resolveBranchId(companyId, branchId);
        Long allocated = null;
        if (isPostgreSQL()) {
            try {
                allocated = sequenceRepository.allocateNext(tenantId, companyId, effectiveBranch, documentType, periodKey);
            } catch (Exception ex) {
                allocated = null;
            }
        }

        if (allocated == null) {
            DocumentSequence sequence = sequenceRepository
                    .findForUpdate(tenantId, companyId, effectiveBranch, documentType, periodKey)
                    .orElseGet(() -> sequenceRepository.save(
                            DocumentSequence.startAt(tenantId, companyId, effectiveBranch, documentType, periodKey)));
            allocated = sequence.allocate();
            sequenceRepository.save(sequence);
        }
        return allocated;
    }

    private long resolveBranchId(Long companyId, Long branchId) {
        if (context != null) {
            Long resolved = context.resolveSequenceBranchId(companyId, branchId, false);
            if (resolved != null && resolved > 0) {
                return resolved;
            }
            throw new IllegalStateException(
                    "Branch context is missing; cannot resolve sales document sequence without a valid branch");
        }
        if (branchId != null && branchId > 0) {
            return branchId;
        }
        Long active = BranchContext.getBranchId();
        if (active != null && active > 0) {
            return active;
        }
        throw new IllegalStateException(
                "Branch context is missing; cannot resolve sales document sequence without a valid branch");
    }

    private boolean isPostgreSQL() {
        try {
            String dbName = entityManager.unwrap(org.hibernate.Session.class)
                    .doReturningWork(connection -> connection.getMetaData().getDatabaseProductName());
            return dbName != null && dbName.toLowerCase().contains("postgres");
        } catch (Exception e) {
            return false;
        }
    }
}
