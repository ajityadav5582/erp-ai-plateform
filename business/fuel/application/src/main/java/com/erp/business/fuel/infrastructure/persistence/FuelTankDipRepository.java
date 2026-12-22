package com.erp.business.fuel.infrastructure.persistence;

import com.erp.business.fuel.domain.FuelTankDip;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FuelTankDipRepository extends JpaRepository<FuelTankDip, Long> {

    List<FuelTankDip> findAllScoped(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            Long tankId
    );

    Optional<FuelTankDip> findByIdAndTenantIdAndCompanyId(Long id, Long tenantId, Long companyId);
}