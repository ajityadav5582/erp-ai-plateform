package com.erp.business.hr.application.port.out;

import com.erp.business.hr.application.model.AttendanceModels.AttendanceSummaryDto;
import com.erp.business.hr.application.model.AttendanceModels.UpsertAttendanceSummaryRequest;

import java.util.List;
import java.util.Optional;

public interface AttendanceSummaryPort {

    List<AttendanceSummaryDto> listByPeriod(Long tenantId, Long companyId, Long branchId, int bsYear, int bsMonth);

    Optional<AttendanceSummaryDto> findByEmployeeAndPeriod(
            Long tenantId,
            Long companyId,
            Long employeeId,
            int bsYear,
            int bsMonth
    );

    AttendanceSummaryDto upsert(
            Long tenantId,
            Long companyId,
            Long branchId,
            UpsertAttendanceSummaryRequest request
    );
}
