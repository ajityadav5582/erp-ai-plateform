package com.erp.platform.shared.infrastructure.persistence;

import com.erp.platform.shared.domain.DocumentSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository("documentSequenceRepository")
public interface DocumentSequenceRepository extends JpaRepository<DocumentSequence, Long> {

    Optional<DocumentSequence> findByTenantIdAndCompanyIdAndDocumentTypeAndPeriodKey(
            Long tenantId, Long companyId, String documentType, String periodKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM PlatformDocumentSequence s WHERE s.tenantId = :tenantId " +
            "AND s.companyId = :companyId AND s.documentType = :documentType " +
            "AND s.periodKey = :periodKey")
    Optional<DocumentSequence> findForUpdate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("documentType") String documentType,
            @Param("periodKey") String periodKey);

    @Query(value = """
            INSERT INTO document_sequences (tenant_id, company_id, document_type, period_key, current_value, last_allocated_at)
            VALUES (:tenantId, :companyId, :documentType, :periodKey, 1, NOW())
            ON CONFLICT (tenant_id, company_id, document_type, period_key)
            DO UPDATE SET current_value = document_sequences.current_value + 1,
                          last_allocated_at = NOW()
            RETURNING current_value
            """, nativeQuery = true)
    Long allocateNext(@Param("tenantId") Long tenantId,
                      @Param("companyId") Long companyId,
                      @Param("documentType") String documentType,
                      @Param("periodKey") String periodKey);
}
