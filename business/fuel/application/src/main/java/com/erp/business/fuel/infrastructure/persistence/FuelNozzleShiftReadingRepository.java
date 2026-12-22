package com.erp.business.fuel.infrastructure.persistence;

import com.erp.business.fuel.domain.FuelNozzleShiftReading;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FuelNozzleShiftReadingRepository extends JpaRepository<FuelNozzleShiftReading, Long> {

    List<FuelNozzleShiftReading> findByTenantIdAndCompanyIdAndShiftIdOrderByIdAsc(
            Long tenantId,
            Long companyId,
            Long shiftId
    );

    Optional<FuelNozzleShiftReading> findByTenantIdAndCompanyIdAndShiftIdAndNozzleId(
            Long tenantId,
            Long companyId,
            Long shiftId,
            Long nozzleId
    );
}