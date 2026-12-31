package com.erp.business.hr.infrastructure.persistence.repository;

import com.erp.business.hr.application.model.HrEnums.PayrollRunStatus;
import com.erp.business.hr.infrastructure.persistence.entity.PayrollRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PayrollRunJpaRepository extends JpaRepository<PayrollRunEntity, Long> {

    Optional<PayrollRunEntity> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    @Query("""
            SELECT r FROM PayrollRunEntity r
            WHERE r.tenantId = :tenantId
              AND r.companyId = :companyId
              AND (:branchId IS NULL OR r.branchId = :branchId)
              AND (:bsYear IS NULL OR r.bsYear = :bsYear)
              AND (:bsMonth IS NULL OR r.bsMonth = :bsMonth)
              AND (:status IS NULL OR r.status = :status)
            ORDER BY r.bsYear DESC, r.bsMonth DESC, r.id DESC
            """)
    List<PayrollRunEntity> findScoped(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("bsYear") Integer bsYear,
            @Param("bsMonth") Integer bsMonth,
            @Param("status") PayrollRunStatus status
    );

    @Query("""
            SELECT COUNT(r) FROM PayrollRunEntity r
            WHERE r.tenantId = :tenantId
              AND r.companyId = :companyId
              AND ((:branchId IS NULL AND r.branchId IS NULL) OR r.branchId = :branchId)
              AND r.bsYear = :bsYear
              AND r.bsMonth = :bsMonth
            """)
    long countForPeriod(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("bsYear") int bsYear,
            @Param("bsMonth") int bsMonth
    );
}
