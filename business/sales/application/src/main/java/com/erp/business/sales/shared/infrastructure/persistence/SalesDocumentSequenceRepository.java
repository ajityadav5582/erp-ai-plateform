package com.erp.business.sales.shared.infrastructure.persistence;

import com.erp.business.sales.shared.domain.DocumentSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

@org.springframework.stereotype.Repository("salesDocumentSequenceRepository")
public interface SalesDocumentSequenceRepository extends JpaRepository<DocumentSequence, Long> {

    Optional<DocumentSequence> findByTenantIdAndCompanyIdAndBranchIdAndDocumentTypeAndPeriodKey(
            Long tenantId, Long companyId, Long branchId, String documentType, String periodKey);

    default Optional<DocumentSequence> findByTenantIdAndCompanyIdAndDocumentTypeAndPeriodKey(
            Long tenantId, Long companyId, String documentType, String periodKey) {
        return findByTenantIdAndCompanyIdAndBranchIdAndDocumentTypeAndPeriodKey(
                tenantId, companyId, 0L, documentType, periodKey);
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SalesDocumentSequence s WHERE s.tenantId = :tenantId " +
            "AND s.companyId = :companyId AND s.branchId = :branchId " +
            "AND s.documentType = :documentType AND s.periodKey = :periodKey")
    Optional<DocumentSequence> findForUpdate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("documentType") String documentType,
            @Param("periodKey") String periodKey);

    default Optional<DocumentSequence> findForUpdate(
            Long tenantId, Long companyId, String documentType, String periodKey) {
        return findForUpdate(tenantId, companyId, 0L, documentType, periodKey);
    }

    @Query(value = """
            INSERT INTO sales_document_sequences (tenant_id, company_id, branch_id, document_type, period_key, current_value, last_allocated_at)
            VALUES (:tenantId, :companyId, :branchId, :documentType, :periodKey, 1, NOW())
            ON CONFLICT (tenant_id, company_id, branch_id, document_type, period_key)
            DO UPDATE SET current_value = sales_document_sequences.current_value + 1,
                          last_allocated_at = NOW()
            RETURNING current_value
            """, nativeQuery = true)
    Long allocateNext(@Param("tenantId") Long tenantId,
                      @Param("companyId") Long companyId,
                      @Param("branchId") Long branchId,
                      @Param("documentType") String documentType,
                      @Param("periodKey") String periodKey);

    default Long allocateNext(Long tenantId, Long companyId, String documentType, String periodKey) {
        return allocateNext(tenantId, companyId, 0L, documentType, periodKey);
    }
}
