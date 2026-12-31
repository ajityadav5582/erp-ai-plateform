package com.erp.business.hr.infrastructure.persistence.repository;

import com.erp.business.hr.application.model.HrEnums.PayrollLoanStatus;
import com.erp.business.hr.infrastructure.persistence.entity.PayrollLoanEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PayrollLoanJpaRepository extends JpaRepository<PayrollLoanEntity, Long> {

    Optional<PayrollLoanEntity> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    @Query("""
            SELECT l FROM PayrollLoanEntity l
            WHERE l.tenantId = :tenantId
              AND l.companyId = :companyId
              AND (:branchId IS NULL OR l.branchId = :branchId)
              AND (:employeeId IS NULL OR l.employeeId = :employeeId)
              AND (:status IS NULL OR l.status = :status)
            ORDER BY l.id DESC
            """)
    List<PayrollLoanEntity> findScoped(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("employeeId") Long employeeId,
            @Param("status") PayrollLoanStatus status
    );
}
