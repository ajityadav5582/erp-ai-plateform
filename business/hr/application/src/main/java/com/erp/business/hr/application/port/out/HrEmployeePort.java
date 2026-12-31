package com.erp.business.hr.application.port.out;

import com.erp.business.hr.application.model.EmployeeModels.CreateEmployeeRequest;
import com.erp.business.hr.application.model.EmployeeModels.EmployeeDto;
import com.erp.business.hr.application.model.EmployeeModels.UpdateEmployeeRequest;
import com.erp.business.hr.application.model.HrEnums.EmployeeStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HrEmployeePort {

    List<EmployeeDto> searchEmployees(
            Long tenantId,
            Long companyId,
            Long branchId,
            String department,
            EmployeeStatus status,
            String search
    );

    List<EmployeeDto> findActiveEmployeesForRun(Long tenantId, Long companyId, Long branchId);

    Optional<EmployeeDto> findById(Long tenantId, Long companyId, Long id);

    Optional<EmployeeDto> findByEmployeeCode(Long tenantId, Long companyId, String employeeCode);

    boolean existsByEmployeeCode(Long tenantId, Long companyId, String employeeCode);

    boolean isUserLinkedToOtherEmployee(Long userId, Long excludeEmployeeId);

    EmployeeDto createEmployee(Long tenantId, Long companyId, Long resolvedBranchId, CreateEmployeeRequest request);

    EmployeeDto updateEmployee(Long tenantId, Long companyId, Long id, Long resolvedBranchId, UpdateEmployeeRequest request);

    EmployeeDto updateStatus(Long tenantId, Long companyId, Long id, EmployeeStatus status, LocalDate exitDate);
}
