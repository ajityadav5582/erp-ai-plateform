package com.erp.business.hr.infrastructure.persistence.adapter;

import com.erp.business.hr.application.model.EmployeeModels.CreateEmployeeRequest;
import com.erp.business.hr.application.model.EmployeeModels.EmployeeDto;
import com.erp.business.hr.application.model.EmployeeModels.UpdateEmployeeRequest;
import com.erp.business.hr.application.model.HrEnums.EmployeeStatus;
import com.erp.business.hr.application.model.HrEnums.EmploymentType;
import com.erp.business.hr.application.model.HrEnums.Gender;
import com.erp.business.hr.application.model.HrEnums.MaritalStatus;
import com.erp.business.hr.application.port.out.HrEmployeePort;
import com.erp.business.hr.domain.exception.HrResourceNotFoundException;
import com.erp.business.hr.infrastructure.persistence.entity.HrEmployeeEntity;
import com.erp.business.hr.infrastructure.persistence.repository.HrEmployeeJpaRepository;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.hr.domain.tax.RemoteAreaCategory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class HrEmployeePersistenceAdapter implements HrEmployeePort {

    private final HrEmployeeJpaRepository employeeRepo;

    @Override
    public List<EmployeeDto> searchEmployees(
            Long tenantId,
            Long companyId,
            Long branchId,
            String department,
            EmployeeStatus status,
            String search
    ) {
        String departmentFilter = (department == null || department.isBlank())
                ? ""
                : department.trim().toLowerCase();
        String searchPattern = (search == null || search.isBlank())
                ? ""
                : "%" + search.trim().toLowerCase() + "%";
        return employeeRepo.searchScoped(tenantId, companyId, branchId, departmentFilter, status, searchPattern)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    public List<EmployeeDto> findActiveEmployeesForRun(Long tenantId, Long companyId, Long branchId) {
        return employeeRepo.findActiveForRun(tenantId, companyId, branchId)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    public Optional<EmployeeDto> findById(Long tenantId, Long companyId, Long id) {
        return employeeRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id).map(this::toDto);
    }

    @Override
    public Optional<EmployeeDto> findByEmployeeCode(Long tenantId, Long companyId, String employeeCode) {
        return employeeRepo.findByTenantIdAndCompanyIdAndEmployeeCodeIgnoreCase(tenantId, companyId, employeeCode)
                .map(this::toDto);
    }

    @Override
    public boolean existsByEmployeeCode(Long tenantId, Long companyId, String employeeCode) {
        return employeeRepo.existsByTenantIdAndCompanyIdAndEmployeeCodeIgnoreCase(tenantId, companyId, employeeCode);
    }

    @Override
    public boolean isUserLinkedToOtherEmployee(Long userId, Long excludeEmployeeId) {
        if (excludeEmployeeId == null) {
            return employeeRepo.existsByUserId(userId);
        }
        return employeeRepo.existsByUserIdAndIdNot(userId, excludeEmployeeId);
    }

    @Override
    public EmployeeDto createEmployee(
            Long tenantId,
            Long companyId,
            Long resolvedBranchId,
            CreateEmployeeRequest req
    ) {
        HrEmployeeEntity entity = new HrEmployeeEntity();
        entity.assignScope(tenantId, companyId);
        entity.setBranchId(resolvedBranchId);
        entity.setUserId(req.userId());
        entity.setEmployeeCode(req.employeeCode().trim().toUpperCase());
        entity.setFullName(req.fullName().trim());
        entity.setPanNo(trimOrNull(req.panNo()));
        entity.setSsfNo(trimOrNull(req.ssfNo()));
        entity.setEpfNo(trimOrNull(req.epfNo()));
        entity.setCitNo(trimOrNull(req.citNo()));
        entity.setMaritalStatus(req.maritalStatus() != null ? req.maritalStatus() : MaritalStatus.SINGLE);
        entity.setGender(req.gender() != null ? req.gender() : Gender.MALE);
        entity.setDisabled(req.disabled());
        entity.setRemoteAreaCategory(req.remoteAreaCategory() != null ? req.remoteAreaCategory() : RemoteAreaCategory.NONE);
        entity.setEmploymentType(req.employmentType() != null ? req.employmentType() : EmploymentType.FULL_TIME);
        entity.setDepartment(trimOrNull(req.department()));
        entity.setDesignation(trimOrNull(req.designation()));
        entity.setBankName(trimOrNull(req.bankName()));
        entity.setBankAccountNo(trimOrNull(req.bankAccountNo()));
        entity.setJoinDate(req.joinDate());
        entity.setStatus(EmployeeStatus.ACTIVE);
        entity.setSalaryStructureId(req.salaryStructureId());
        entity.setBaseMonthlySalary(req.baseMonthlySalary());
        return toDto(employeeRepo.save(entity));
    }

    @Override
    public EmployeeDto updateEmployee(
            Long tenantId,
            Long companyId,
            Long id,
            Long resolvedBranchId,
            UpdateEmployeeRequest req
    ) {
        HrEmployeeEntity entity = employeeRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new HrResourceNotFoundException("Employee", id));
        entity.setBranchId(resolvedBranchId);
        entity.setUserId(req.userId());
        entity.setFullName(req.fullName().trim());
        entity.setPanNo(trimOrNull(req.panNo()));
        entity.setSsfNo(trimOrNull(req.ssfNo()));
        entity.setEpfNo(trimOrNull(req.epfNo()));
        entity.setCitNo(trimOrNull(req.citNo()));
        entity.setMaritalStatus(req.maritalStatus() != null ? req.maritalStatus() : MaritalStatus.SINGLE);
        entity.setGender(req.gender() != null ? req.gender() : Gender.MALE);
        entity.setDisabled(req.disabled());
        entity.setRemoteAreaCategory(req.remoteAreaCategory() != null ? req.remoteAreaCategory() : RemoteAreaCategory.NONE);
        entity.setEmploymentType(req.employmentType() != null ? req.employmentType() : EmploymentType.FULL_TIME);
        entity.setDepartment(trimOrNull(req.department()));
        entity.setDesignation(trimOrNull(req.designation()));
        entity.setBankName(trimOrNull(req.bankName()));
        entity.setBankAccountNo(trimOrNull(req.bankAccountNo()));
        entity.setJoinDate(req.joinDate());
        entity.setExitDate(req.exitDate());
        entity.setSalaryStructureId(req.salaryStructureId());
        entity.setBaseMonthlySalary(req.baseMonthlySalary());
        return toDto(employeeRepo.save(entity));
    }

    @Override
    public EmployeeDto updateStatus(Long tenantId, Long companyId, Long id, EmployeeStatus status, LocalDate exitDate) {
        HrEmployeeEntity entity = employeeRepo.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new HrResourceNotFoundException("Employee", id));
        entity.setStatus(status);
        entity.setExitDate(exitDate);
        return toDto(employeeRepo.save(entity));
    }

    private EmployeeDto toDto(HrEmployeeEntity e) {
        String joinDateNp = formatBs(e.getJoinDate());
        String exitDateNp = formatBs(e.getExitDate());
        return new EmployeeDto(
                e.getId(),
                e.getBranchId(),
                e.getUserId(),
                e.getEmployeeCode(),
                e.getFullName(),
                e.getPanNo(),
                e.getSsfNo(),
                e.getEpfNo(),
                e.getCitNo(),
                e.getMaritalStatus(),
                e.getGender(),
                e.isDisabled(),
                e.getRemoteAreaCategory(),
                e.getEmploymentType(),
                e.getDepartment(),
                e.getDesignation(),
                e.getBankName(),
                e.getBankAccountNo(),
                e.getJoinDate(),
                joinDateNp,
                e.getExitDate(),
                exitDateNp,
                e.getStatus(),
                e.getSalaryStructureId(),
                e.getBaseMonthlySalary()
        );
    }

    private String formatBs(LocalDate adDate) {
        if (adDate == null || !NepaliDateConverter.isConvertible(adDate)) {
            return null;
        }
        return NepaliDateConverter.format(adDate);
    }

    private String trimOrNull(String value) {
        return value != null && !value.isBlank() ? value.trim() : null;
    }
}
