package com.erp.business.hr.application.service;

import com.erp.business.hr.application.model.EmployeeModels.CreateEmployeeRequest;
import com.erp.business.hr.application.model.EmployeeModels.EmployeeDto;
import com.erp.business.hr.application.model.EmployeeModels.UpdateEmployeeRequest;
import com.erp.business.hr.application.model.EmployeeModels.UpdateEmployeeStatusRequest;
import com.erp.business.hr.application.model.HrEnums.EmployeeStatus;
import com.erp.business.hr.application.port.out.HrEmployeePort;
import com.erp.business.hr.application.port.out.PayrollConfigPort;
import com.erp.business.hr.domain.exception.HrConflictException;
import com.erp.business.hr.domain.exception.HrResourceNotFoundException;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.infrastructure.persistence.UserRepository;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.erp.business.hr.interfaces.security.HrPermissions.EMPLOYEE_CREATE;
import static com.erp.business.hr.interfaces.security.HrPermissions.EMPLOYEE_UPDATE;
import static com.erp.business.hr.interfaces.security.HrPermissions.EMPLOYEE_VIEW;
import static com.erp.business.hr.interfaces.security.HrPermissions.MODULE_HR;

@Service
@RequiredArgsConstructor
@RequiresModule(MODULE_HR)
public class HrEmployeeService {

    private final HrEmployeePort employeePort;
    private final PayrollConfigPort configPort;
    private final UserRepository userRepository;
    private final BusinessContextAccessor context;
    private final BranchScopeGuard branchScopeGuard;

    @Transactional(readOnly = true)
    @RequiresPermission(EMPLOYEE_VIEW)
    public List<EmployeeDto> listEmployees(Long requestedBranchId, String department, EmployeeStatus status, String search) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long branchId = branchScopeGuard.resolveAuthorizedReadBranch(requestedBranchId, true);
        return employeePort.searchEmployees(tenantId, companyId, branchId, department, status, search);
    }

    @Transactional(readOnly = true)
    @RequiresPermission(EMPLOYEE_VIEW)
    public EmployeeDto getEmployee(Long id) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        EmployeeDto employee = employeePort.findById(tenantId, companyId, id)
                .orElseThrow(() -> new HrResourceNotFoundException("Employee", id));
        branchScopeGuard.assertEntityBranchAccess(employee.branchId());
        return employee;
    }

    @Transactional
    @RequiresPermission(EMPLOYEE_CREATE)
    public EmployeeDto createEmployee(CreateEmployeeRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long resolvedBranchId = resolveBranchForWrite(request.branchId());

        String code = request.employeeCode().trim().toUpperCase();
        if (employeePort.existsByEmployeeCode(tenantId, companyId, code)) {
            throw new HrConflictException("Employee code already exists: " + code);
        }
        validateUserLink(tenantId, request.userId(), null);
        validateStructure(tenantId, companyId, request.salaryStructureId());

        return employeePort.createEmployee(tenantId, companyId, resolvedBranchId, request);
    }

    @Transactional
    @RequiresPermission(EMPLOYEE_UPDATE)
    public EmployeeDto updateEmployee(Long id, UpdateEmployeeRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        EmployeeDto existing = employeePort.findById(tenantId, companyId, id)
                .orElseThrow(() -> new HrResourceNotFoundException("Employee", id));
        branchScopeGuard.assertEntityBranchAccess(existing.branchId());

        Long resolvedBranchId = request.branchId() != null
                ? resolveBranchForWrite(request.branchId())
                : existing.branchId();
        validateUserLink(tenantId, request.userId(), id);
        validateStructure(tenantId, companyId, request.salaryStructureId());

        return employeePort.updateEmployee(tenantId, companyId, id, resolvedBranchId, request);
    }

    @Transactional
    @RequiresPermission(EMPLOYEE_UPDATE)
    public EmployeeDto updateStatus(Long id, UpdateEmployeeStatusRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        EmployeeDto existing = employeePort.findById(tenantId, companyId, id)
                .orElseThrow(() -> new HrResourceNotFoundException("Employee", id));
        branchScopeGuard.assertEntityBranchAccess(existing.branchId());
        return employeePort.updateStatus(tenantId, companyId, id, request.status(), request.exitDate());
    }

    private Long resolveBranchForWrite(Long requestedBranchId) {
        if (requestedBranchId != null) {
            return branchScopeGuard.resolveWritableBranch(requestedBranchId);
        }
        Long currentBranch = branchScopeGuard.currentBranchOrNull();
        if (currentBranch != null) {
            return branchScopeGuard.resolveWritableBranch(currentBranch);
        }
        if (branchScopeGuard.hasAllBranchAccess()) {
            return null;
        }
        return branchScopeGuard.requireWritableBranch();
    }

    private void validateUserLink(Long tenantId, Long userId, Long excludeEmployeeId) {
        if (userId == null) {
            return;
        }
        userRepository.findByIdAndTenantId(userId, tenantId)
                .orElseThrow(() -> new HrResourceNotFoundException("User", userId));
        if (employeePort.isUserLinkedToOtherEmployee(userId, excludeEmployeeId)) {
            throw new HrConflictException("User ID " + userId + " is already linked to another employee");
        }
    }

    private void validateStructure(Long tenantId, Long companyId, Long salaryStructureId) {
        if (salaryStructureId == null) {
            return;
        }
        configPort.findStructureById(tenantId, companyId, salaryStructureId)
                .orElseThrow(() -> new HrResourceNotFoundException("Salary structure", salaryStructureId));
    }
}
