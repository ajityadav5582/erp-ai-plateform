package com.erp.business.sales.shared.numbering;

import com.erp.business.sales.shared.domain.DocumentSequence;
import com.erp.business.sales.shared.infrastructure.persistence.SalesDocumentSequenceRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Allocates the next human-readable document number for a scope and period in Sales.
 *
 * <p>The whole method runs in one transaction and takes a pessimistic write lock
 * on the counter row, so two concurrent requests cannot read the same value and
 * issue the same number.
 */
@Service("salesDocumentNumberService")
public class SalesDocumentNumberService {

    /** Zero-padded width of the numeric part, e.g. {@code SO-000042}. */
    private static final int DEFAULT_WIDTH = 6;

    private final SalesDocumentSequenceRepository sequenceRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public SalesDocumentNumberService(SalesDocumentSequenceRepository sequenceRepository) {
        this.sequenceRepository = sequenceRepository;
    }

    /**
     * Allocates and formats the next number for the given document family.
     */
    @Transactional
    public String nextNumber(Long tenantId, Long companyId, String documentType,
                             String periodKey, String prefix) {
        return nextNumber(tenantId, companyId, documentType, periodKey, prefix, DEFAULT_WIDTH);
    }

    /**
     * Allocates and formats the next number with an explicit zero-pad width.
     */
    @Transactional
    public String nextNumber(Long tenantId, Long companyId, String documentType,
                             String periodKey, String prefix, int width) {
        Long allocated = allocate(tenantId, companyId, documentType, periodKey);
        return DocumentSequence.format(allocated, prefix, width);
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

    @Transactional(readOnly = true)
    public String peekNextNumber(Long tenantId, Long companyId, String documentType,
                                String periodKey, String prefix, int width) {
        long allocated = sequenceRepository
                .findByTenantIdAndCompanyIdAndDocumentTypeAndPeriodKey(tenantId, companyId, documentType, periodKey)
                .map(s -> s.getCurrentValue() + 1)
                .orElse(1L);
        return prefix + String.format("%0" + Math.max(width, 1) + "d", allocated);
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
        // Detect on every call so a cached value can never go stale across
        // profiles (e.g. H2 in tests vs. Postgres in prod). The metadata lookup
        // is cheap and only runs on the allocation path.
        try {
            String dbName = entityManager.unwrap(org.hibernate.Session.class)
                    .doReturningWork(connection -> connection.getMetaData().getDatabaseProductName());
            return dbName != null && dbName.toLowerCase().contains("postgres");
        } catch (Exception e) {
            return false;
        }
    }
}

