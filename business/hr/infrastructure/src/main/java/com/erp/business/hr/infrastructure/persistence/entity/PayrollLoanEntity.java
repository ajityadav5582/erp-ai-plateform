package com.erp.business.hr.infrastructure.persistence.entity;

import com.erp.business.hr.application.model.HrEnums.PayrollLoanStatus;
import com.erp.business.hr.application.model.HrEnums.PayrollLoanType;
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
import java.time.LocalDate;

@Entity
@Table(name = "payroll_loans")
@Getter
@Setter
public class PayrollLoanEntity extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_OPTIONAL;
    }

    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "loan_type", nullable = false, length = 20)
    private PayrollLoanType loanType;

    @Column(name = "principal_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal principalAmount;

    @Column(name = "interest_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal interestRate = BigDecimal.ZERO;

    @Column(name = "installment_count", nullable = false)
    private int installmentCount;

    @Column(name = "monthly_emi", nullable = false, precision = 19, scale = 4)
    private BigDecimal monthlyEmi = BigDecimal.ZERO;

    @Column(name = "outstanding_balance", nullable = false, precision = 19, scale = 4)
    private BigDecimal outstandingBalance = BigDecimal.ZERO;

    @Column(name = "disbursed_date")
    private LocalDate disbursedDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PayrollLoanStatus status = PayrollLoanStatus.REQUESTED;

    @Column(name = "source_reference", length = 100)
    private String sourceReference;
}
