package com.erp.business.hr.infrastructure.persistence.adapter;

import com.erp.business.hr.application.model.AttendanceModels.AttendanceSummaryDto;
import com.erp.business.hr.application.model.AttendanceModels.UpsertAttendanceSummaryRequest;
import com.erp.business.hr.application.port.out.AttendanceSummaryPort;
import com.erp.business.hr.infrastructure.persistence.entity.HrAttendanceSummaryEntity;
import com.erp.business.hr.infrastructure.persistence.entity.HrEmployeeEntity;
import com.erp.business.hr.infrastructure.persistence.repository.HrAttendanceSummaryJpaRepository;
import com.erp.business.hr.infrastructure.persistence.repository.HrEmployeeJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class AttendanceSummaryPersistenceAdapter implements AttendanceSummaryPort {

    private final HrAttendanceSummaryJpaRepository attendanceRepo;
    private final HrEmployeeJpaRepository employeeRepo;

    @Override
    public List<AttendanceSummaryDto> listByPeriod(Long tenantId, Long companyId, Long branchId, int bsYear, int bsMonth) {
        List<HrAttendanceSummaryEntity> rows = attendanceRepo.findByPeriodScoped(
                tenantId, companyId, branchId, bsYear, bsMonth);
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> employeeIds = rows.stream().map(HrAttendanceSummaryEntity::getEmployeeId).distinct().toList();
        Map<Long, HrEmployeeEntity> empMap = employeeRepo
                .findAllByTenantIdAndCompanyIdAndIdIn(tenantId, companyId, employeeIds)
                .stream()
                .collect(Collectors.toMap(HrEmployeeEntity::getId, Function.identity()));
        return rows.stream().map(r -> toDto(r, empMap.get(r.getEmployeeId()))).toList();
    }

    @Override
    public Optional<AttendanceSummaryDto> findByEmployeeAndPeriod(
            Long tenantId,
            Long companyId,
            Long employeeId,
            int bsYear,
            int bsMonth
    ) {
        return attendanceRepo.findByTenantIdAndCompanyIdAndEmployeeIdAndBsYearAndBsMonth(
                        tenantId, companyId, employeeId, bsYear, bsMonth)
                .map(r -> {
                    HrEmployeeEntity emp = employeeRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, employeeId)
                            .orElse(null);
                    return toDto(r, emp);
                });
    }

    @Override
    public AttendanceSummaryDto upsert(
            Long tenantId,
            Long companyId,
            Long branchId,
            UpsertAttendanceSummaryRequest req
    ) {
        HrAttendanceSummaryEntity entity = attendanceRepo
                .findByTenantIdAndCompanyIdAndEmployeeIdAndBsYearAndBsMonth(
                        tenantId, companyId, req.employeeId(), req.bsYear(), req.bsMonth())
                .orElseGet(HrAttendanceSummaryEntity::new);
        entity.assignScope(tenantId, companyId);
        entity.setBranchId(branchId);
        entity.setEmployeeId(req.employeeId());
        entity.setFiscalYearId(req.fiscalYearId());
        entity.setBsYear(req.bsYear());
        entity.setBsMonth(req.bsMonth());
        entity.setPresentDays(req.presentDays());
        entity.setPaidLeaveDays(req.paidLeaveDays());
        entity.setUnpaidLeaveDays(req.unpaidLeaveDays());
        entity.setOvertimeHours(req.overtimeHours());

        HrAttendanceSummaryEntity saved = attendanceRepo.save(entity);
        HrEmployeeEntity emp = employeeRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, req.employeeId())
                .orElse(null);
        return toDto(saved, emp);
    }

    private AttendanceSummaryDto toDto(HrAttendanceSummaryEntity e, HrEmployeeEntity emp) {
        return new AttendanceSummaryDto(
                e.getId(),
                e.getBranchId(),
                e.getEmployeeId(),
                emp != null ? emp.getEmployeeCode() : null,
                emp != null ? emp.getFullName() : null,
                e.getFiscalYearId(),
                e.getBsYear(),
                e.getBsMonth(),
                e.getPresentDays(),
                e.getPaidLeaveDays(),
                e.getUnpaidLeaveDays(),
                e.getOvertimeHours()
        );
    }
}
