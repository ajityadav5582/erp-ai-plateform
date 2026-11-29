package com.erp.business.sales.shared.infrastructure.persistence;

import com.erp.business.sales.shared.domain.DocumentSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Persistence port for the document-number counters.
 */
@org.springframework.stereotype.Repository("salesDocumentSequenceRepository")
public interface SalesDocumentSequenceRepository extends JpaRepository<DocumentSequence, Long> {

    Optional<DocumentSequence> findByTenantIdAndCompanyIdAndDocumentTypeAndPeriodKey(
            Long tenantId, Long companyId, String documentType, String periodKey);

    /**
     * Pessimistic write lock on the counter row.
     *
     * <p>Load-increment-save without this lock is a lost-update race: two concurrent
     * requests read the same value and issue the same document number. Duplicate
     * numbers make the audit trail ambiguous, so the lock is mandatory rather than an
     * optimisation. The caller must already hold a transaction; the lock is released
     * at commit.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SalesDocumentSequence s WHERE s.tenantId = :tenantId " +
            "AND s.companyId = :companyId AND s.documentType = :documentType " +
            "AND s.periodKey = :periodKey")
    Optional<DocumentSequence> findForUpdate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("documentType") String documentType,
            @Param("periodKey") String periodKey);

    @Query(value = """
            INSERT INTO sales_document_sequences (tenant_id, company_id, document_type, period_key, current_value, last_allocated_at)
            VALUES (:tenantId, :companyId, :documentType, :periodKey, 1, NOW())
            ON CONFLICT (tenant_id, company_id, document_type, period_key)
            DO UPDATE SET current_value = sales_document_sequences.current_value + 1,
                          last_allocated_at = NOW()
            RETURNING current_value
            """, nativeQuery = true)
    Long allocateNext(@Param("tenantId") Long tenantId,
                      @Param("companyId") Long companyId,
                      @Param("documentType") String documentType,
                      @Param("periodKey") String periodKey);
}
