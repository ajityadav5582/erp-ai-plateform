package com.erp.business.hr.infrastructure.persistence.repository;

import com.erp.business.hr.infrastructure.persistence.entity.PayrollRunItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public interface PayrollRunItemJpaRepository extends JpaRepository<PayrollRunItemEntity, Long> {

    List<PayrollRunItemEntity> findAllByTenantIdAndCompanyIdAndPayrollRunIdOrderByIdAsc(
            Long tenantId, Long companyId, Long payrollRunId);

    void deleteAllByTenantIdAndCompanyIdAndPayrollRunId(Long tenantId, Long companyId, Long payrollRunId);

    @Query("""
            SELECT COALESCE(SUM(i.monthlyTds + i.monthlySst), 0)
            FROM PayrollRunItemEntity i
            JOIN PayrollRunEntity r ON i.payrollRunId = r.id
            WHERE i.tenantId = :tenantId
              AND i.companyId = :companyId
              AND r.tenantId = :tenantId
              AND r.companyId = :companyId
              AND r.fiscalYearId = :fiscalYearId
              AND i.employeeId = :employeeId
              AND r.id <> :excludeRunId
              AND r.status IN ('APPROVED', 'DISBURSED')
            """)
    BigDecimal sumYtdTaxForEmployee(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("fiscalYearId") Long fiscalYearId,
            @Param("employeeId") Long employeeId,
            @Param("excludeRunId") Long excludeRunId
    );
}
