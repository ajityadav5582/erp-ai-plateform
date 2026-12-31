package com.erp.business.hr.infrastructure.persistence.entity;

import com.erp.business.hr.application.model.HrEnums.EmployeeStatus;
import com.erp.business.hr.application.model.HrEnums.EmploymentType;
import com.erp.business.hr.application.model.HrEnums.Gender;
import com.erp.business.hr.application.model.HrEnums.MaritalStatus;
import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.TenantScopedEntity;
import com.erp.platform.hr.domain.tax.RemoteAreaCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "hr_employees")
@Getter
@Setter
public class HrEmployeeEntity extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_OPTIONAL;
    }

    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "user_id", unique = true)
    private Long userId;

    @Column(name = "employee_code", nullable = false, length = 40)
    private String employeeCode;

    @Column(name = "full_name", nullable = false, length = 200)
    private String fullName;

    @Column(name = "pan_no", length = 30)
    private String panNo;

    @Column(name = "ssf_no", length = 40)
    private String ssfNo;

    @Column(name = "epf_no", length = 40)
    private String epfNo;

    @Column(name = "cit_no", length = 40)
    private String citNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "marital_status", nullable = false, length = 16)
    private MaritalStatus maritalStatus = MaritalStatus.SINGLE;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", nullable = false, length = 16)
    private Gender gender = Gender.MALE;

    @Column(name = "is_disabled", nullable = false)
    private boolean disabled = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "remote_area_category", nullable = false, length = 10)
    private RemoteAreaCategory remoteAreaCategory = RemoteAreaCategory.NONE;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", nullable = false, length = 20)
    private EmploymentType employmentType = EmploymentType.FULL_TIME;

    @Column(name = "department", length = 120)
    private String department;

    @Column(name = "designation", length = 120)
    private String designation;

    @Column(name = "bank_name", length = 150)
    private String bankName;

    @Column(name = "bank_account_no", length = 100)
    private String bankAccountNo;

    @Column(name = "join_date", nullable = false)
    private LocalDate joinDate;

    @Column(name = "exit_date")
    private LocalDate exitDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EmployeeStatus status = EmployeeStatus.ACTIVE;

    @Column(name = "salary_structure_id")
    private Long salaryStructureId;

    @Column(name = "base_monthly_salary", nullable = false, precision = 19, scale = 4)
    private BigDecimal baseMonthlySalary = BigDecimal.ZERO;
}
