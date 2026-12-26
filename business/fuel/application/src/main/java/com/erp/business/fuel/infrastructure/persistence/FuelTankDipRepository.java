package com.erp.business.fuel.infrastructure.persistence;

import com.erp.business.fuel.domain.FuelTankDip;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FuelTankDipRepository extends JpaRepository<FuelTankDip, Long> {

    @Query("""
        SELECT d FROM FuelTankDip d
        WHERE d.tenantId = :tenantId
          AND d.companyId = :companyId
          AND (:branchId IS NULL OR d.branchId = :branchId)
          AND (:fiscalYearId IS NULL OR d.fiscalYearId = :fiscalYearId)
          AND (:tankId IS NULL OR d.tankId = :tankId)
        ORDER BY d.id DESC
    """)
    List<FuelTankDip> findAllScoped(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("fiscalYearId") Long fiscalYearId,
            @Param("tankId") Long tankId
    );


    Optional<FuelTankDip> findByIdAndTenantIdAndCompanyId(Long id, Long tenantId, Long companyId);
}