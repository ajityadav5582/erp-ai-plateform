package com.erp.business.hr.infrastructure.web;

import com.erp.business.hr.application.model.HrEnums.PayrollRunStatus;
import com.erp.business.hr.application.model.PayrollRunModels.ApprovePayrollRunRequest;
import com.erp.business.hr.application.model.PayrollRunModels.CalculatePayrollRunRequest;
import com.erp.business.hr.application.model.PayrollRunModels.CreatePayrollRunRequest;
import com.erp.business.hr.application.model.PayrollRunModels.DisbursePayrollRunRequest;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunDto;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunItemDto;
import com.erp.business.hr.application.service.PayrollExportService;
import com.erp.business.hr.application.service.PayrollRunService;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.erp.business.hr.interfaces.security.HrPermissions.MODULE_HR;
import static com.erp.business.hr.interfaces.security.HrPermissions.PAYROLL_APPROVE;
import static com.erp.business.hr.interfaces.security.HrPermissions.PAYROLL_CREATE;
import static com.erp.business.hr.interfaces.security.HrPermissions.PAYROLL_DISBURSE;
import static com.erp.business.hr.interfaces.security.HrPermissions.PAYROLL_VIEW;

@RestController
@RequestMapping("/api/v1/hr/payroll-runs")
@RequiredArgsConstructor
@RequiresModule(MODULE_HR)
public class HrPayrollRunController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private static final MediaType CSV_MEDIA_TYPE = MediaType.parseMediaType("text/csv;charset=UTF-8");

    private final PayrollRunService runService;
    private final PayrollExportService exportService;

    @GetMapping
    @RequiresPermission(PAYROLL_VIEW)
    public ResponseEntity<List<PayrollRunDto>> listRuns(
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "bsYear", required = false) Integer bsYear,
            @RequestParam(name = "bsMonth", required = false) Integer bsMonth,
            @RequestParam(name = "status", required = false) PayrollRunStatus status
    ) {
        return ResponseEntity.ok(runService.listRuns(branchId, bsYear, bsMonth, status));
    }

    @PostMapping
    @RequiresPermission(PAYROLL_CREATE)
    public ResponseEntity<PayrollRunDto> createDraftRun(@Valid @RequestBody CreatePayrollRunRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(runService.createDraftRun(request));
    }

    @GetMapping("/{id:\\d+}")
    @RequiresPermission(PAYROLL_VIEW)
    public ResponseEntity<PayrollRunDto> getRun(@PathVariable("id") Long id) {
        return ResponseEntity.ok(runService.getRun(id));
    }

    @PostMapping("/{id:\\d+}/calculate")
    @RequiresPermission(PAYROLL_CREATE)
    public ResponseEntity<PayrollRunDto> calculateRun(
            @PathVariable("id") Long id,
            @RequestBody(required = false) CalculatePayrollRunRequest request
    ) {
        String fiscalYearLabel = request != null ? request.fiscalYearLabel() : null;
        return ResponseEntity.ok(runService.calculateRun(id, fiscalYearLabel));
    }

    @PostMapping("/{id:\\d+}/approve")
    @RequiresPermission(PAYROLL_APPROVE)
    public ResponseEntity<PayrollRunDto> approveRun(
            @PathVariable("id") Long id,
            @RequestBody(required = false) ApprovePayrollRunRequest request
    ) {
        return ResponseEntity.ok(runService.approveRun(id, request));
    }

    @PostMapping("/{id:\\d+}/disburse")
    @RequiresPermission(PAYROLL_DISBURSE)
    public ResponseEntity<PayrollRunDto> disburseRun(
            @PathVariable("id") Long id,
            @RequestBody(required = false) DisbursePayrollRunRequest request
    ) {
        return ResponseEntity.ok(runService.disburseRun(id, request));
    }

    @GetMapping("/{id:\\d+}/items")
    @RequiresPermission(PAYROLL_VIEW)
    public ResponseEntity<List<PayrollRunItemDto>> getRunItems(@PathVariable("id") Long id) {
        return ResponseEntity.ok(runService.getRunItems(id));
    }

    @GetMapping("/{id:\\d+}/payslips/{itemId:\\d+}/pdf")
    @RequiresPermission(PAYROLL_VIEW)
    public ResponseEntity<byte[]> downloadSinglePayslipPdf(
            @PathVariable("id") Long id,
            @PathVariable("itemId") Long itemId
    ) {
        String prefix = exportService.resolveRunFilePrefix(id);
        byte[] bytes = exportService.exportSinglePayslipPdf(id, itemId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + prefix + "-payslip-" + itemId + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    @GetMapping("/{id:\\d+}/payslips/pdf")
    @RequiresPermission(PAYROLL_VIEW)
    public ResponseEntity<byte[]> downloadAllPayslipsPdf(@PathVariable("id") Long id) {
        String prefix = exportService.resolveRunFilePrefix(id);
        byte[] bytes = exportService.exportAllPayslipsPdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + prefix + "-payslips.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    @GetMapping("/{id:\\d+}/exports/salary-sheet.xlsx")
    @RequiresPermission(PAYROLL_VIEW)
    public ResponseEntity<byte[]> exportSalarySheetExcel(@PathVariable("id") Long id) {
        String prefix = exportService.resolveRunFilePrefix(id);
        byte[] bytes = exportService.exportSalarySheetExcel(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + prefix + "-salary-sheet.xlsx\"")
                .contentType(XLSX_MEDIA_TYPE)
                .body(bytes);
    }

    @GetMapping("/{id:\\d+}/exports/etds.csv")
    @RequiresPermission(PAYROLL_VIEW)
    public ResponseEntity<byte[]> exportEtdsCsv(@PathVariable("id") Long id) {
        String prefix = exportService.resolveRunFilePrefix(id);
        byte[] bytes = exportService.exportEtdsCsv(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + prefix + "-etds.csv\"")
                .contentType(CSV_MEDIA_TYPE)
                .body(bytes);
    }

    @GetMapping("/{id:\\d+}/exports/ssf.xlsx")
    @RequiresPermission(PAYROLL_VIEW)
    public ResponseEntity<byte[]> exportSsfExcel(@PathVariable("id") Long id) {
        String prefix = exportService.resolveRunFilePrefix(id);
        byte[] bytes = exportService.exportSsfExcel(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + prefix + "-ssf-upload.xlsx\"")
                .contentType(XLSX_MEDIA_TYPE)
                .body(bytes);
    }

    @GetMapping("/{id:\\d+}/exports/bank-transfer.xlsx")
    @RequiresPermission(PAYROLL_VIEW)
    public ResponseEntity<byte[]> exportBankTransferExcel(@PathVariable("id") Long id) {
        String prefix = exportService.resolveRunFilePrefix(id);
        byte[] bytes = exportService.exportBankTransferExcel(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + prefix + "-bank-transfer.xlsx\"")
                .contentType(XLSX_MEDIA_TYPE)
                .body(bytes);
    }
}
