package com.erp.business.hr.infrastructure.persistence.repository;

import com.erp.business.hr.infrastructure.persistence.entity.HrAttendanceSummaryEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface HrAttendanceSummaryJpaRepository extends JpaRepository<HrAttendanceSummaryEntity, Long> {

    @Query("""
            SELECT a FROM HrAttendanceSummaryEntity a
            WHERE a.tenantId = :tenantId
              AND a.companyId = :companyId
              AND a.bsYear = :bsYear
              AND a.bsMonth = :bsMonth
              AND (:branchId IS NULL OR a.branchId = :branchId)
            ORDER BY a.employeeId ASC
            """)
    List<HrAttendanceSummaryEntity> findByPeriodScoped(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("bsYear") int bsYear,
            @Param("bsMonth") int bsMonth
    );

    Optional<HrAttendanceSummaryEntity> findByTenantIdAndCompanyIdAndEmployeeIdAndBsYearAndBsMonth(
            Long tenantId, Long companyId, Long employeeId, int bsYear, int bsMonth);
}
