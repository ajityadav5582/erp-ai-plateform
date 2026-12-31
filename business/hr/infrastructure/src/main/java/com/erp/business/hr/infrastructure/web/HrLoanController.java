package com.erp.business.hr.infrastructure.web;

import com.erp.business.hr.application.model.HrEnums.PayrollLoanStatus;
import com.erp.business.hr.application.model.PayrollLoanModels.DisburseLoanRequest;
import com.erp.business.hr.application.model.PayrollLoanModels.PayrollLoanDto;
import com.erp.business.hr.application.model.PayrollLoanModels.RequestLoanCommand;
import com.erp.business.hr.application.model.PayrollLoanModels.SkipInstallmentRequest;
import com.erp.business.hr.application.service.PayrollLoanService;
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
@RequestMapping("/api/v1/hr/loans")
@RequiredArgsConstructor
@RequiresModule(MODULE_HR)
public class HrLoanController {

    private final PayrollLoanService loanService;

    @GetMapping
    @RequiresPermission(PAYROLL_VIEW)
    public ResponseEntity<List<PayrollLoanDto>> listLoans(
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "employeeId", required = false) Long employeeId,
            @RequestParam(name = "status", required = false) PayrollLoanStatus status
    ) {
        return ResponseEntity.ok(loanService.listLoans(branchId, employeeId, status));
    }

    @PostMapping
    @RequiresPermission(PAYROLL_CREATE)
    public ResponseEntity<PayrollLoanDto> requestLoan(@Valid @RequestBody RequestLoanCommand request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(loanService.requestLoan(request));
    }

    @PostMapping("/{id:\\d+}/approve")
    @RequiresPermission(PAYROLL_APPROVE)
    public ResponseEntity<PayrollLoanDto> approveLoan(@PathVariable("id") Long id) {
        return ResponseEntity.ok(loanService.approveLoan(id));
    }

    @PostMapping("/{id:\\d+}/disburse")
    @RequiresPermission(PAYROLL_DISBURSE)
    public ResponseEntity<PayrollLoanDto> disburseLoan(
            @PathVariable("id") Long id,
            @Valid @RequestBody DisburseLoanRequest request
    ) {
        return ResponseEntity.ok(loanService.disburseLoan(id, request));
    }

    @PostMapping("/{id:\\d+}/installments/{installmentId:\\d+}/skip")
    @RequiresPermission(PAYROLL_APPROVE)
    public ResponseEntity<PayrollLoanDto> skipInstallment(
            @PathVariable("id") Long id,
            @PathVariable("installmentId") Long installmentId,
            @Valid @RequestBody SkipInstallmentRequest request
    ) {
        return ResponseEntity.ok(loanService.skipInstallment(id, installmentId, request.reason()));
    }
}
