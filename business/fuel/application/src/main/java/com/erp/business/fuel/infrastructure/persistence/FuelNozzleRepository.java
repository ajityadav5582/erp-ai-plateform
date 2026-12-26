package com.erp.business.fuel.infrastructure.persistence;

import com.erp.business.fuel.domain.FuelNozzle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FuelNozzleRepository extends JpaRepository<FuelNozzle, Long> {

@Query("""
        SELECT n FROM FuelNozzle n
        WHERE n.tenantId = :tenantId
          AND n.companyId = :companyId
          AND (:branchId IS NULL OR n.branchId = :branchId)
        ORDER BY n.code ASC
    """)
    List<FuelNozzle> findAllScoped(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId
    );


    List<FuelNozzle> findByTenantIdAndCompanyIdAndBranchIdAndIsActiveTrueOrderByCodeAsc(
            Long tenantId,
            Long companyId,
            Long branchId
    );

    Optional<FuelNozzle> findByIdAndTenantIdAndCompanyId(Long id, Long tenantId, Long companyId);

    boolean existsByTenantIdAndCompanyIdAndBranchIdAndCode(
            Long tenantId,
            Long companyId,
            Long branchId,
            String code
    );
}