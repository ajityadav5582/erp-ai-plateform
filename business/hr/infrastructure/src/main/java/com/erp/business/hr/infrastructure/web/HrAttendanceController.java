package com.erp.business.hr.infrastructure.web;

import com.erp.business.hr.application.model.AttendanceModels.AttendanceCsvImportResponse;
import com.erp.business.hr.application.model.AttendanceModels.AttendanceSummaryDto;
import com.erp.business.hr.application.model.AttendanceModels.UpsertAttendanceSummaryRequest;
import com.erp.business.hr.application.service.AttendanceSummaryService;
import com.erp.business.hr.domain.exception.HrValidationException;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static com.erp.business.hr.interfaces.security.HrPermissions.ATTENDANCE_UPDATE;
import static com.erp.business.hr.interfaces.security.HrPermissions.ATTENDANCE_VIEW;
import static com.erp.business.hr.interfaces.security.HrPermissions.MODULE_HR;

@RestController
@RequestMapping("/api/v1/hr/attendance-summaries")
@RequiredArgsConstructor
@RequiresModule(MODULE_HR)
public class HrAttendanceController {

    private final AttendanceSummaryService attendanceService;

    @GetMapping
    @RequiresPermission(ATTENDANCE_VIEW)
    public ResponseEntity<List<AttendanceSummaryDto>> listSummaries(
            @RequestParam(name = "bsYear") int bsYear,
            @RequestParam(name = "bsMonth") int bsMonth,
            @RequestParam(name = "branchId", required = false) Long branchId
    ) {
        return ResponseEntity.ok(attendanceService.listSummaries(bsYear, bsMonth, branchId));
    }

    @PutMapping
    @RequiresPermission(ATTENDANCE_UPDATE)
    public ResponseEntity<AttendanceSummaryDto> upsertSummary(
            @Valid @RequestBody UpsertAttendanceSummaryRequest request
    ) {
        return ResponseEntity.ok(attendanceService.upsertSummary(request));
    }

    @PostMapping(value = "/import-csv", consumes = {MediaType.TEXT_PLAIN_VALUE, MediaType.APPLICATION_OCTET_STREAM_VALUE})
    @RequiresPermission(ATTENDANCE_UPDATE)
    public ResponseEntity<AttendanceCsvImportResponse> importCsvBody(
            @RequestParam(name = "bsYear") int bsYear,
            @RequestParam(name = "bsMonth") int bsMonth,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestBody String csvContent
    ) {
        return ResponseEntity.ok(attendanceService.importCsv(bsYear, bsMonth, branchId, csvContent));
    }

    @PostMapping(value = "/import-csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(ATTENDANCE_UPDATE)
    public ResponseEntity<AttendanceCsvImportResponse> importCsvFile(
            @RequestParam(name = "bsYear") int bsYear,
            @RequestParam(name = "bsMonth") int bsMonth,
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam("file") MultipartFile file
    ) {
        try {
            String content = new String(file.getBytes(), StandardCharsets.UTF_8);
            return ResponseEntity.ok(attendanceService.importCsv(bsYear, bsMonth, branchId, content));
        } catch (IOException ex) {
            throw new HrValidationException("Failed to read uploaded CSV file: " + ex.getMessage());
        }
    }
}
