package com.erp.platform.shared.numbering;

import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.shared.domain.DocumentSequence;
import com.erp.platform.shared.infrastructure.persistence.DocumentSequenceRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DocumentNumberService {

    private static final int DEFAULT_WIDTH = 6;

    private final DocumentSequenceRepository sequenceRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public DocumentNumberService(@Qualifier("documentSequenceRepository") DocumentSequenceRepository sequenceRepository) {
        this.sequenceRepository = sequenceRepository;
    }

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

    @Transactional
    public String nextNumber(Long tenantId, Long companyId, String documentType,
                             String periodKey, String prefix, int width) {
        return nextNumber(tenantId, companyId, BranchContext.getBranchId(), documentType, periodKey, prefix, width);
    }

    @Transactional
    public String nextNumber(Long tenantId, Long companyId, Long branchId, String documentType,
                             String periodKey, String prefix, int width) {
        Long allocated = allocate(tenantId, companyId, branchId, documentType, periodKey);
        return prefix + String.format("%0" + Math.max(width, 1) + "d", allocated);
    }

    @Transactional(readOnly = true)
    public String peekNextNumber(Long tenantId, Long companyId, String documentType,
                                 String periodKey, String prefix, int width) {
        long effectiveBranch = normalizeBranchId(BranchContext.getBranchId());
        return sequenceRepository
                .findByTenantIdAndCompanyIdAndBranchIdAndDocumentTypeAndPeriodKey(
                        tenantId, companyId, effectiveBranch, documentType, periodKey)
                .map(s -> prefix + String.format("%0" + Math.max(width, 1) + "d", s.getCurrentValue() + 1))
                .orElseGet(() -> prefix + String.format("%0" + Math.max(width, 1) + "d", 1));
    }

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
        long effectiveBranch = normalizeBranchId(branchId);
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

    private Long allocate(Long tenantId, Long companyId, Long branchId, String documentType, String periodKey) {
        long effectiveBranch = normalizeBranchId(branchId);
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

    private static long normalizeBranchId(Long branchId) {
        return (branchId != null && branchId > 0) ? branchId : 0L;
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
