package com.erp.business.pos.shared.numbering;

import com.erp.business.pos.shared.domain.DocumentSequence;
import com.erp.business.pos.shared.infrastructure.persistence.PosDocumentSequenceRepository;
import com.erp.platform.common.tenancy.BranchContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service("posDocumentNumberService")
public class PosDocumentNumberService {

    private static final int DEFAULT_WIDTH = 6;

    private final PosDocumentSequenceRepository sequenceRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public PosDocumentNumberService(PosDocumentSequenceRepository sequenceRepository) {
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
        return DocumentSequence.format(allocated, prefix, width);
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

    private Long allocate(Long tenantId, Long companyId, Long branchId, String documentType, String periodKey) {
        long effectiveBranch = (branchId != null && branchId > 0) ? branchId : 0L;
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
