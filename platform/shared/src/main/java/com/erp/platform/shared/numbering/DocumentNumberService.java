package com.erp.platform.shared.numbering;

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
        return nextNumber(tenantId, companyId, documentType, periodKey, prefix, DEFAULT_WIDTH);
    }

    @Transactional
    public String nextNumber(Long tenantId, Long companyId, String documentType,
                             String periodKey, String prefix, int width) {
        Long allocated = allocate(tenantId, companyId, documentType, periodKey);
        return prefix + String.format("%0" + Math.max(width, 1) + "d", allocated);
    }

    /**
     * Preview the next number WITHOUT consuming it. Non-authoritative: concurrent
     * allocations may change the value before the caller actually allocates.
     */
    @Transactional(readOnly = true)
    public String peekNextNumber(Long tenantId, Long companyId, String documentType,
                                String periodKey, String prefix, int width) {
        return sequenceRepository
                .findByTenantIdAndCompanyIdAndDocumentTypeAndPeriodKey(tenantId, companyId, documentType, periodKey)
                .map(s -> prefix + String.format("%0" + Math.max(width, 1) + "d", s.getCurrentValue() + 1))
                .orElseGet(() -> prefix + String.format("%0" + Math.max(width, 1) + "d", 1));
    }

    /**
     * Allocates and formats the next document number according to the Nepal IRD pattern:
     * {@code <prefix><000001>-<branchCode>-<fiscalYearCode>}
     * for example: {@code SL000001-BRA-083/84}.
     */
    @Transactional
    public String nextFormattedNumber(Long tenantId, Long companyId, String documentType,
                                      String periodKey, String prefix, String branchCode,
                                      String fiscalYearCode, int width) {
        Long allocated = allocate(tenantId, companyId, documentType, periodKey);
        String bCode = (branchCode != null && !branchCode.isBlank()) ? branchCode.trim().toUpperCase() : "HO";
        String fyCode = (fiscalYearCode != null && !fiscalYearCode.isBlank()) ? fiscalYearCode.trim() : "081/82";
        return String.format("%s%0" + Math.max(width, 1) + "d-%s-%s", prefix, allocated, bCode, fyCode);
    }

    /** Preview variant of {@link #nextFormattedNumber} that does not consume a number. */
    @Transactional(readOnly = true)
    public String peekNextFormattedNumber(Long tenantId, Long companyId, String documentType,
                                         String periodKey, String prefix, String branchCode,
                                         String fiscalYearCode, int width) {
        long allocated = sequenceRepository
                .findByTenantIdAndCompanyIdAndDocumentTypeAndPeriodKey(tenantId, companyId, documentType, periodKey)
                .map(s -> s.getCurrentValue() + 1)
                .orElse(1L);
        String bCode = (branchCode != null && !branchCode.isBlank()) ? branchCode.trim().toUpperCase() : "HO";
        String fyCode = (fiscalYearCode != null && !fiscalYearCode.isBlank()) ? fiscalYearCode.trim() : "081/82";
        return String.format("%s%0" + Math.max(width, 1) + "d-%s-%s", prefix, allocated, bCode, fyCode);
    }

    private Long allocate(Long tenantId, Long companyId, String documentType, String periodKey) {
        Long allocated = null;
        if (isPostgreSQL()) {
            try {
                allocated = sequenceRepository.allocateNext(tenantId, companyId, documentType, periodKey);
            } catch (Exception ex) {
                allocated = null;
            }
        }

        if (allocated == null) {
            DocumentSequence sequence = sequenceRepository
                    .findForUpdate(tenantId, companyId, documentType, periodKey)
                    .orElseGet(() -> sequenceRepository.save(
                            DocumentSequence.startAt(tenantId, companyId, documentType, periodKey)));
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
