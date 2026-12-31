package com.erp.business.hr.application.model;

import com.erp.platform.hr.domain.tax.RemoteAreaCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public final class EmployeeModels {

    private EmployeeModels() {
    }

    public record EmployeeDto(
            Long id,
            Long branchId,
            Long userId,
            String employeeCode,
            String fullName,
            String panNo,
            String ssfNo,
            String epfNo,
            String citNo,
            HrEnums.MaritalStatus maritalStatus,
            HrEnums.Gender gender,
            boolean disabled,
            RemoteAreaCategory remoteAreaCategory,
            HrEnums.EmploymentType employmentType,
            String department,
            String designation,
            String bankName,
            String bankAccountNo,
            LocalDate joinDate,
            String joinDateNp,
            LocalDate exitDate,
            String exitDateNp,
            HrEnums.EmployeeStatus status,
            Long salaryStructureId,
            BigDecimal baseMonthlySalary
    ) {
    }

    public record CreateEmployeeRequest(
            Long branchId,
            Long userId,
            @NotBlank String employeeCode,
            @NotBlank String fullName,
            String panNo,
            String ssfNo,
            String epfNo,
            String citNo,
            HrEnums.MaritalStatus maritalStatus,
            HrEnums.Gender gender,
            boolean disabled,
            RemoteAreaCategory remoteAreaCategory,
            HrEnums.EmploymentType employmentType,
            String department,
            String designation,
            String bankName,
            String bankAccountNo,
            @NotNull LocalDate joinDate,
            Long salaryStructureId,
            @NotNull @DecimalMin("0") BigDecimal baseMonthlySalary
    ) {
    }

    public record UpdateEmployeeRequest(
            Long branchId,
            Long userId,
            @NotBlank String fullName,
            String panNo,
            String ssfNo,
            String epfNo,
            String citNo,
            HrEnums.MaritalStatus maritalStatus,
            HrEnums.Gender gender,
            boolean disabled,
            RemoteAreaCategory remoteAreaCategory,
            HrEnums.EmploymentType employmentType,
            String department,
            String designation,
            String bankName,
            String bankAccountNo,
            @NotNull LocalDate joinDate,
            LocalDate exitDate,
            Long salaryStructureId,
            @NotNull @DecimalMin("0") BigDecimal baseMonthlySalary
    ) {
    }

    public record UpdateEmployeeStatusRequest(
            @NotNull HrEnums.EmployeeStatus status,
            LocalDate exitDate
    ) {
    }
}
