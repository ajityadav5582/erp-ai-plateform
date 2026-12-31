package com.erp.business.hr.application.model;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public final class AttendanceModels {

    private AttendanceModels() {
    }

    public record AttendanceSummaryDto(
            Long id,
            Long branchId,
            Long employeeId,
            String employeeCode,
            String employeeName,
            Long fiscalYearId,
            int bsYear,
            int bsMonth,
            BigDecimal presentDays,
            BigDecimal paidLeaveDays,
            BigDecimal unpaidLeaveDays,
            BigDecimal overtimeHours
    ) {
    }

    public record UpsertAttendanceSummaryRequest(
            Long branchId,
            @NotNull Long employeeId,
            Long fiscalYearId,
            @Min(2000) @Max(2199) int bsYear,
            @Min(1) @Max(12) int bsMonth,
            @NotNull @DecimalMin("0") BigDecimal presentDays,
            @NotNull @DecimalMin("0") BigDecimal paidLeaveDays,
            @NotNull @DecimalMin("0") BigDecimal unpaidLeaveDays,
            @NotNull @DecimalMin("0") BigDecimal overtimeHours
    ) {
    }

    public record AttendanceCsvImportResponse(
            int processedCount,
            List<AttendanceSummaryDto> summaries
    ) {
    }
}
