package com.erp.business.hr.infrastructure.persistence.entity;

import com.erp.business.hr.application.model.HrEnums.PayrollItemPaymentStatus;
import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payroll_run_items")
@Getter
@Setter
public class PayrollRunItemEntity extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_OPTIONAL;
    }

    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "payroll_run_id", nullable = false)
    private Long payrollRunId;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "gross_pay", nullable = false, precision = 19, scale = 4)
    private BigDecimal grossPay = BigDecimal.ZERO;

    @Column(name = "ssf_employee", nullable = false, precision = 19, scale = 4)
    private BigDecimal ssfEmployee = BigDecimal.ZERO;

    @Column(name = "ssf_employer", nullable = false, precision = 19, scale = 4)
    private BigDecimal ssfEmployer = BigDecimal.ZERO;

    @Column(name = "epf_employee", nullable = false, precision = 19, scale = 4)
    private BigDecimal epfEmployee = BigDecimal.ZERO;

    @Column(name = "epf_employer", nullable = false, precision = 19, scale = 4)
    private BigDecimal epfEmployer = BigDecimal.ZERO;

    @Column(name = "cit_deduction", nullable = false, precision = 19, scale = 4)
    private BigDecimal citDeduction = BigDecimal.ZERO;

    @Column(name = "taxable_annual_income", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxableAnnualIncome = BigDecimal.ZERO;

    @Column(name = "monthly_tds", nullable = false, precision = 19, scale = 4)
    private BigDecimal monthlyTds = BigDecimal.ZERO;

    @Column(name = "monthly_sst", nullable = false, precision = 19, scale = 4)
    private BigDecimal monthlySst = BigDecimal.ZERO;

    @Column(name = "loan_deduction", nullable = false, precision = 19, scale = 4)
    private BigDecimal loanDeduction = BigDecimal.ZERO;

    @Column(name = "unpaid_leave_deduction", nullable = false, precision = 19, scale = 4)
    private BigDecimal unpaidLeaveDeduction = BigDecimal.ZERO;

    @Column(name = "overtime_pay", nullable = false, precision = 19, scale = 4)
    private BigDecimal overtimePay = BigDecimal.ZERO;

    @Column(name = "net_pay", nullable = false, precision = 19, scale = 4)
    private BigDecimal netPay = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 20)
    private PayrollItemPaymentStatus paymentStatus = PayrollItemPaymentStatus.PENDING;

    @Column(name = "payment_method", length = 30)
    private String paymentMethod;

    @Column(name = "paid_at")
    private Instant paidAt;
}
