package com.erp.business.fuel.infrastructure.persistence;

import com.erp.business.fuel.domain.FuelMeterShift;
import com.erp.business.fuel.domain.FuelShiftStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FuelMeterShiftRepository extends JpaRepository<FuelMeterShift, Long>, FuelMeterShiftRepositoryCustom {

    List<FuelMeterShift> findAllScoped(
            Long tenantId,
            Long companyId,
            Long branchId,
            FuelShiftStatus status,
            Long fiscalYearId
    );

    Optional<FuelMeterShift> findByIdAndTenantIdAndCompanyId(Long id, Long tenantId, Long companyId);

    long countByTenantIdAndCompanyIdAndFiscalYearIdAndBranchId(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            Long branchId
    );

    boolean existsByTenantIdAndCompanyIdAndShiftNumber(Long tenantId, Long companyId, String shiftNumber);

    boolean existsByTenantIdAndCompanyIdAndBranchIdAndStatus(
            Long tenantId,
            Long companyId,
            Long branchId,
            FuelShiftStatus status
    );

    List<FuelMeterShift> findByTenantIdAndCompanyIdAndStatusAndWalkInInvoicedFalse(
            Long tenantId,
            Long companyId,
            FuelShiftStatus status
    );

    List<FuelMeterShift> findByStatusAndWalkInInvoicedFalse(FuelShiftStatus status);
}