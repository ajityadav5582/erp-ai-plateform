package com.erp.business.hr.infrastructure.persistence.repository;

import com.erp.business.hr.application.model.HrEnums.EmployeeStatus;
import com.erp.business.hr.infrastructure.persistence.entity.HrEmployeeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface HrEmployeeJpaRepository extends JpaRepository<HrEmployeeEntity, Long> {

    Optional<HrEmployeeEntity> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<HrEmployeeEntity> findByTenantIdAndCompanyIdAndEmployeeCodeIgnoreCase(
            Long tenantId, Long companyId, String employeeCode);

    boolean existsByTenantIdAndCompanyIdAndEmployeeCodeIgnoreCase(Long tenantId, Long companyId, String employeeCode);

    boolean existsByUserId(Long userId);

    boolean existsByUserIdAndIdNot(Long userId, Long id);

    List<HrEmployeeEntity> findAllByTenantIdAndCompanyIdAndIdIn(Long tenantId, Long companyId, Collection<Long> ids);

    @Query("""
            SELECT e FROM HrEmployeeEntity e
            WHERE e.tenantId = :tenantId
              AND e.companyId = :companyId
              AND (:branchId IS NULL OR e.branchId = :branchId)
              AND (:departmentFilter = '' OR LOWER(COALESCE(e.department, '')) = :departmentFilter)
              AND (:status IS NULL OR e.status = :status)
              AND (:searchPattern = ''
                   OR LOWER(e.fullName) LIKE :searchPattern
                   OR LOWER(e.employeeCode) LIKE :searchPattern
                   OR LOWER(COALESCE(e.panNo, '')) LIKE :searchPattern)
            ORDER BY e.employeeCode ASC
            """)
    List<HrEmployeeEntity> searchScoped(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("departmentFilter") String departmentFilter,
            @Param("status") EmployeeStatus status,
            @Param("searchPattern") String searchPattern
    );

    @Query("""
            SELECT e FROM HrEmployeeEntity e
            WHERE e.tenantId = :tenantId
              AND e.companyId = :companyId
              AND e.status = 'ACTIVE'
              AND (:branchId IS NULL OR e.branchId = :branchId)
            ORDER BY e.employeeCode ASC
            """)
    List<HrEmployeeEntity> findActiveForRun(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId
    );
}
