package com.erp.business.pos.service.sequence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface FiscalBillSequenceRepository extends JpaRepository<FiscalBillSequenceEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM FiscalBillSequenceEntity f WHERE f.tenantId = :tenantId " +
            "AND f.companyId = :companyId AND f.branchId = :branchId " +
            "AND f.fiscalYearId = :fiscalYearId AND f.documentType = :docType")
    Optional<FiscalBillSequenceEntity> findForUpdate(@Param("tenantId") Long tenantId,
                                                     @Param("companyId") Long companyId,
                                                     @Param("branchId") Long branchId,
                                                     @Param("fiscalYearId") Long fiscalYearId,
                                                     @Param("docType") String docType);

    default Optional<FiscalBillSequenceEntity> findForUpdate(Long tenantId, Long companyId, Long fiscalYearId, String docType) {
        return findForUpdate(tenantId, companyId, 0L, fiscalYearId, docType);
    }

    @Query(value = """
            INSERT INTO fiscal_bill_sequences (tenant_id, company_id, branch_id, fiscal_year_id, document_type, prefix, current_value, updated_at)
            VALUES (:tenantId, :companyId, :branchId, :fiscalYearId, :docType, :prefix, 1, NOW())
            ON CONFLICT (tenant_id, company_id, branch_id, fiscal_year_id, document_type)
            DO UPDATE SET current_value = fiscal_bill_sequences.current_value + 1, updated_at = NOW()
            RETURNING prefix || LPAD(current_value::text, 7, '0')
            """, nativeQuery = true)
    String allocateNext(@Param("tenantId") Long tenantId,
                        @Param("companyId") Long companyId,
                        @Param("branchId") Long branchId,
                        @Param("fiscalYearId") Long fiscalYearId,
                        @Param("docType") String docType,
                        @Param("prefix") String prefix);

    default String allocateNext(Long tenantId, Long companyId, Long fiscalYearId, String docType, String prefix) {
        return allocateNext(tenantId, companyId, 0L, fiscalYearId, docType, prefix);
    }
}
