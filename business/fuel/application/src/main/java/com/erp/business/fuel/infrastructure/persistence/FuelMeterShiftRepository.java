package com.erp.business.fuel.infrastructure.persistence;

import com.erp.business.fuel.domain.FuelMeterShift;
import com.erp.business.fuel.domain.FuelShiftStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FuelMeterShiftRepository extends JpaRepository<FuelMeterShift, Long>, FuelMeterShiftRepositoryCustom {

    @Query("""
        SELECT s FROM FuelMeterShift s
        WHERE s.tenantId = :tenantId
          AND s.companyId = :companyId
          AND (:branchId IS NULL OR s.branchId = :branchId)
          AND (:status IS NULL OR s.status = :status)
          AND (:fiscalYearId IS NULL OR s.fiscalYearId = :fiscalYearId)
        ORDER BY s.id DESC
    """)
    List<FuelMeterShift> findAllScoped(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("status") FuelShiftStatus status,
            @Param("fiscalYearId") Long fiscalYearId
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