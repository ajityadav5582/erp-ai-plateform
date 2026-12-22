package com.erp.business.fuel.infrastructure.persistence;

import com.erp.business.fuel.domain.FuelTank;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FuelTankRepository extends JpaRepository<FuelTank, Long> {

    List<FuelTank> findAllScoped(Long tenantId, Long companyId, Long branchId);

    Optional<FuelTank> findByIdAndTenantIdAndCompanyId(Long id, Long tenantId, Long companyId);

    boolean existsByTenantIdAndCompanyIdAndBranchIdAndCode(
            Long tenantId,
            Long companyId,
            Long branchId,
            String code
    );
}