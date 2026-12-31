package com.erp.business.hr.infrastructure.persistence.entity;

import com.erp.business.hr.application.model.HrEnums.AttendanceMode;
import com.erp.business.hr.application.model.HrEnums.PayCycle;
import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.TenantScopedEntity;
import com.erp.platform.hr.domain.tax.PayrollRoundingMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "payroll_configs")
@Getter
@Setter
public class PayrollConfigEntity extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_OPTIONAL;
    }

    @Column(name = "branch_id")
    private Long branchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "pay_cycle", nullable = false, length = 20)
    private PayCycle payCycle = PayCycle.MONTHLY;

    @Enumerated(EnumType.STRING)
    @Column(name = "attendance_mode", nullable = false, length = 25)
    private AttendanceMode attendanceMode = AttendanceMode.MANUAL_SUMMARY;

    @Column(name = "enable_ssf", nullable = false)
    private boolean enableSsf = true;

    @Column(name = "ssf_employee_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal ssfEmployeeRate = new BigDecimal("11.00");

    @Column(name = "ssf_employer_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal ssfEmployerRate = new BigDecimal("20.00");

    @Column(name = "auto_waive_sst_for_ssf", nullable = false)
    private boolean autoWaiveSstForSsf = true;

    @Column(name = "enable_epf", nullable = false)
    private boolean enableEpf = false;

    @Column(name = "epf_employee_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal epfEmployeeRate = new BigDecimal("10.00");

    @Column(name = "epf_employer_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal epfEmployerRate = new BigDecimal("10.00");

    @Column(name = "enable_cit", nullable = false)
    private boolean enableCit = false;

    @Column(name = "standard_working_days", nullable = false)
    private int standardWorkingDays = 26;

    @Column(name = "overtime_multiplier", nullable = false, precision = 4, scale = 2)
    private BigDecimal overtimeMultiplier = new BigDecimal("1.50");

    @Enumerated(EnumType.STRING)
    @Column(name = "rounding_mode", nullable = false, length = 20)
    private PayrollRoundingMode roundingMode = PayrollRoundingMode.NEAREST_RUPEE;

    @Column(name = "salary_expense_account_id")
    private Long salaryExpenseAccountId;

    @Column(name = "employer_ssf_expense_account_id")
    private Long employerSsfExpenseAccountId;

    @Column(name = "salary_payable_account_id")
    private Long salaryPayableAccountId;

    @Column(name = "ssf_payable_account_id")
    private Long ssfPayableAccountId;

    @Column(name = "tds_payable_account_id")
    private Long tdsPayableAccountId;

    @Column(name = "epf_payable_account_id")
    private Long epfPayableAccountId;

    @Column(name = "cit_payable_account_id")
    private Long citPayableAccountId;

    @Column(name = "advance_receivable_account_id")
    private Long advanceReceivableAccountId;

    @Column(name = "default_payment_account_id")
    private Long defaultPaymentAccountId;
}
