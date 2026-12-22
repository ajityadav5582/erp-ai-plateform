package com.erp.business.procurement.shared.infrastructure.persistence;

import com.erp.business.procurement.shared.domain.DocumentSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

@org.springframework.stereotype.Repository("procurementDocumentSequenceRepository")
public interface ProcurementDocumentSequenceRepository extends JpaRepository<DocumentSequence, Long> {

    Optional<DocumentSequence> findByTenantIdAndCompanyIdAndBranchIdAndDocumentTypeAndPeriodKey(
            Long tenantId, Long companyId, Long branchId, String documentType, String periodKey);

    default Optional<DocumentSequence> findByTenantIdAndCompanyIdAndDocumentTypeAndPeriodKey(
            Long tenantId, Long companyId, String documentType, String periodKey) {
        return findByTenantIdAndCompanyIdAndBranchIdAndDocumentTypeAndPeriodKey(
                tenantId, companyId, 0L, documentType, periodKey);
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM ProcurementDocumentSequence s WHERE s.tenantId = :tenantId " +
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
}
