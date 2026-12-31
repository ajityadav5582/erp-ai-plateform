package com.erp.business.hr.infrastructure.web;

import com.erp.business.hr.application.model.EmployeeModels.CreateEmployeeRequest;
import com.erp.business.hr.application.model.EmployeeModels.EmployeeDto;
import com.erp.business.hr.application.model.EmployeeModels.UpdateEmployeeRequest;
import com.erp.business.hr.application.model.EmployeeModels.UpdateEmployeeStatusRequest;
import com.erp.business.hr.application.model.HrEnums.EmployeeStatus;
import com.erp.business.hr.application.service.HrEmployeeService;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.erp.business.hr.interfaces.security.HrPermissions.EMPLOYEE_CREATE;
import static com.erp.business.hr.interfaces.security.HrPermissions.EMPLOYEE_UPDATE;
import static com.erp.business.hr.interfaces.security.HrPermissions.EMPLOYEE_VIEW;
import static com.erp.business.hr.interfaces.security.HrPermissions.MODULE_HR;

@RestController
@RequestMapping("/api/v1/hr/employees")
@RequiredArgsConstructor
@RequiresModule(MODULE_HR)
public class HrEmployeeController {

    private final HrEmployeeService employeeService;

    @GetMapping
    @RequiresPermission(EMPLOYEE_VIEW)
    public ResponseEntity<List<EmployeeDto>> listEmployees(
            @RequestParam(name = "branchId", required = false) Long branchId,
            @RequestParam(name = "department", required = false) String department,
            @RequestParam(name = "status", required = false) EmployeeStatus status,
            @RequestParam(name = "search", required = false) String search
    ) {
        return ResponseEntity.ok(employeeService.listEmployees(branchId, department, status, search));
    }

    @PostMapping
    @RequiresPermission(EMPLOYEE_CREATE)
    public ResponseEntity<EmployeeDto> createEmployee(@Valid @RequestBody CreateEmployeeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(employeeService.createEmployee(request));
    }

    @GetMapping("/{id:\\d+}")
    @RequiresPermission(EMPLOYEE_VIEW)
    public ResponseEntity<EmployeeDto> getEmployee(@PathVariable("id") Long id) {
        return ResponseEntity.ok(employeeService.getEmployee(id));
    }

    @PutMapping("/{id:\\d+}")
    @RequiresPermission(EMPLOYEE_UPDATE)
    public ResponseEntity<EmployeeDto> updateEmployee(
            @PathVariable("id") Long id,
            @Valid @RequestBody UpdateEmployeeRequest request
    ) {
        return ResponseEntity.ok(employeeService.updateEmployee(id, request));
    }

    @PatchMapping("/{id:\\d+}/status")
    @RequiresPermission(EMPLOYEE_UPDATE)
    public ResponseEntity<EmployeeDto> updateStatus(
            @PathVariable("id") Long id,
            @Valid @RequestBody UpdateEmployeeStatusRequest request
    ) {
        return ResponseEntity.ok(employeeService.updateStatus(id, request));
    }
}
