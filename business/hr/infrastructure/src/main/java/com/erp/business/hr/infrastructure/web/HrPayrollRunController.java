package com.erp.business.hr.infrastructure.web;

import com.erp.business.hr.application.model.HrEnums.PayrollRunStatus;
import com.erp.business.hr.application.model.PayrollRunModels.ApprovePayrollRunRequest;
import com.erp.business.hr.application.model.PayrollRunModels.CalculatePayrollRunRequest;
import com.erp.business.hr.application.model.PayrollRunModels.CreatePayrollRunRequest;
import com.erp.business.hr.application.model.PayrollRunModels.DisbursePayrollRunRequest;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunDto;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunItemDto;
import com.erp.business.hr.application.service.PayrollRunService;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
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

    private final PayrollRunService runService;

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
}
