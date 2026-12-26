package com.erp.business.fuel.infrastructure.persistence;

import com.erp.business.fuel.domain.FuelTank;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FuelTankRepository extends JpaRepository<FuelTank, Long> {

    @Query("""
        SELECT t FROM FuelTank t
        WHERE t.tenantId = :tenantId
          AND t.companyId = :companyId
          AND (:branchId IS NULL OR t.branchId = :branchId)
        ORDER BY t.code ASC
    """)
    List<FuelTank> findAllScoped(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId
    );


    Optional<FuelTank> findByIdAndTenantIdAndCompanyId(Long id, Long tenantId, Long companyId);

    boolean existsByTenantIdAndCompanyIdAndBranchIdAndCode(
            Long tenantId,
            Long companyId,
            Long branchId,
            String code
    );
}