package com.erp.business.fuel.infrastructure.persistence;

import com.erp.business.fuel.domain.FuelNozzle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FuelNozzleRepository extends JpaRepository<FuelNozzle, Long> {

    List<FuelNozzle> findAllScoped(Long tenantId, Long companyId, Long branchId);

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