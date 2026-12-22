package com.erp.business.fuel.infrastructure.persistence;

import com.erp.business.fuel.domain.FuelMeterShift;
import java.time.LocalDate;
import java.util.List;

public interface FuelMeterShiftRepositoryCustom {

    List<FuelMeterShift> findPostedShiftsForVarianceReport(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            LocalDate fromDate,
            LocalDate toDate,
            Long attendantId
    );
}
