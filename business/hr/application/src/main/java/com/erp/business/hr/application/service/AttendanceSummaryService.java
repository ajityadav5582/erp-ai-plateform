package com.erp.business.hr.application.service;

import com.erp.business.hr.application.model.AttendanceModels.AttendanceCsvImportResponse;
import com.erp.business.hr.application.model.AttendanceModels.AttendanceSummaryDto;
import com.erp.business.hr.application.model.AttendanceModels.UpsertAttendanceSummaryRequest;
import com.erp.business.hr.application.model.EmployeeModels.EmployeeDto;
import com.erp.business.hr.application.port.out.AttendanceSummaryPort;
import com.erp.business.hr.application.port.out.HrEmployeePort;
import com.erp.business.hr.domain.exception.HrResourceNotFoundException;
import com.erp.business.hr.domain.exception.HrValidationException;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static com.erp.business.hr.interfaces.security.HrPermissions.ATTENDANCE_UPDATE;
import static com.erp.business.hr.interfaces.security.HrPermissions.ATTENDANCE_VIEW;
import static com.erp.business.hr.interfaces.security.HrPermissions.MODULE_HR;

@Service
@RequiredArgsConstructor
@RequiresModule(MODULE_HR)
public class AttendanceSummaryService {

    private final AttendanceSummaryPort attendancePort;
    private final HrEmployeePort employeePort;
    private final BusinessContextAccessor context;
    private final BranchScopeGuard branchScopeGuard;

    @Transactional(readOnly = true)
    @RequiresPermission(ATTENDANCE_VIEW)
    public List<AttendanceSummaryDto> listSummaries(int bsYear, int bsMonth, Long requestedBranchId) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long branchId = branchScopeGuard.resolveAuthorizedReadBranch(requestedBranchId, true);
        return attendancePort.listByPeriod(tenantId, companyId, branchId, bsYear, bsMonth);
    }

    @Transactional
    @RequiresPermission(ATTENDANCE_UPDATE)
    public AttendanceSummaryDto upsertSummary(UpsertAttendanceSummaryRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        EmployeeDto employee = employeePort.findById(tenantId, companyId, request.employeeId())
                .orElseThrow(() -> new HrResourceNotFoundException("Employee", request.employeeId()));
        branchScopeGuard.assertEntityBranchAccess(employee.branchId());

        Long effectiveBranchId = request.branchId() != null
                ? branchScopeGuard.resolveWritableBranch(request.branchId())
                : employee.branchId();
        Long fiscalYearId = request.fiscalYearId() != null ? request.fiscalYearId() : context.findFiscalYearId();

        UpsertAttendanceSummaryRequest normalized = new UpsertAttendanceSummaryRequest(
                effectiveBranchId,
                employee.id(),
                fiscalYearId,
                request.bsYear(),
                request.bsMonth(),
                request.presentDays(),
                request.paidLeaveDays(),
                request.unpaidLeaveDays(),
                request.overtimeHours()
        );
        return attendancePort.upsert(tenantId, companyId, effectiveBranchId, normalized);
    }

    @Transactional
    @RequiresPermission(ATTENDANCE_UPDATE)
    public AttendanceCsvImportResponse importCsv(int bsYear, int bsMonth, Long requestedBranchId, String csvContent) {
        if (csvContent == null || csvContent.isBlank()) {
            throw new HrValidationException("CSV content must not be empty");
        }
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long effectiveBranchId = requestedBranchId != null
                ? branchScopeGuard.resolveWritableBranch(requestedBranchId)
                : branchScopeGuard.resolveAuthorizedReadBranch(null, true);
        Long fiscalYearId = context.findFiscalYearId();

        String[] lines = csvContent.split("\\r?\\n");
        List<AttendanceSummaryDto> saved = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            String raw = lines[i].trim();
            if (raw.isEmpty()) {
                continue;
            }
            String[] cols = raw.split(",");
            if (i == 0 && cols[0].trim().equalsIgnoreCase("employeeCode")) {
                continue;
            }
            final int lineNo = i + 1;
            if (cols.length < 5) {
                throw new HrValidationException(
                        "Invalid CSV row at line " + lineNo
                                + ": expected employeeCode,presentDays,paidLeaveDays,unpaidLeaveDays,overtimeHours");
            }
            String employeeCode = cols[0].trim().toUpperCase();
            EmployeeDto employee = employeePort.findByEmployeeCode(tenantId, companyId, employeeCode)
                    .orElseThrow(() -> new HrValidationException(
                            "Unknown employee code at CSV line " + lineNo + ": " + employeeCode));
            branchScopeGuard.assertEntityBranchAccess(employee.branchId());

            BigDecimal presentDays = parseNonNeg(cols[1], lineNo, "presentDays");
            BigDecimal paidLeaveDays = parseNonNeg(cols[2], lineNo, "paidLeaveDays");
            BigDecimal unpaidLeaveDays = parseNonNeg(cols[3], lineNo, "unpaidLeaveDays");
            BigDecimal overtimeHours = parseNonNeg(cols[4], lineNo, "overtimeHours");

            Long rowBranchId = effectiveBranchId != null ? effectiveBranchId : employee.branchId();
            UpsertAttendanceSummaryRequest req = new UpsertAttendanceSummaryRequest(
                    rowBranchId,
                    employee.id(),
                    fiscalYearId,
                    bsYear,
                    bsMonth,
                    presentDays,
                    paidLeaveDays,
                    unpaidLeaveDays,
                    overtimeHours
            );
            saved.add(attendancePort.upsert(tenantId, companyId, rowBranchId, req));
        }

        return new AttendanceCsvImportResponse(saved.size(), saved);
    }

    private BigDecimal parseNonNeg(String raw, int lineNo, String fieldName) {
        try {
            BigDecimal val = new BigDecimal(raw.trim());
            if (val.signum() < 0) {
                throw new HrValidationException(fieldName + " cannot be negative at line " + lineNo);
            }
            return val;
        } catch (NumberFormatException ex) {
            throw new HrValidationException("Invalid decimal for " + fieldName + " at line " + lineNo + ": " + raw);
        }
    }
}
