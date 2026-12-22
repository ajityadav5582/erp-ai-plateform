package com.erp.business.fuel.infrastructure.persistence;

import com.erp.business.fuel.domain.FuelCreditSlip;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FuelCreditSlipRepository extends JpaRepository<FuelCreditSlip, Long> {

    List<FuelCreditSlip> findByTenantIdAndCompanyIdAndShiftIdOrderByIdAsc(
            Long tenantId,
            Long companyId,
            Long shiftId
    );

    Optional<FuelCreditSlip> findByIdAndTenantIdAndCompanyIdAndShiftId(
            Long id,
            Long tenantId,
            Long companyId,
            Long shiftId
    );

    long countByTenantIdAndCompanyIdAndFiscalYearIdAndBranchId(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            Long branchId
    );

    boolean existsByTenantIdAndCompanyIdAndFiscalYearIdAndBranchIdAndSlipNoIgnoreCase(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            Long branchId,
            String slipNo
    );
}