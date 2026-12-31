package com.erp.business.hr.infrastructure.persistence.entity;

import com.erp.business.hr.application.model.HrEnums.LoanInstallmentStatus;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "payroll_loan_installments")
@Getter
@Setter
public class PayrollLoanInstallmentEntity extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;

    @Column(name = "loan_id", nullable = false)
    private Long loanId;

    @Column(name = "installment_no", nullable = false)
    private int installmentNo;

    @Column(name = "due_bs_year", nullable = false)
    private int dueBsYear;

    @Column(name = "due_bs_month", nullable = false)
    private int dueBsMonth;

    @Column(name = "principal_part", nullable = false, precision = 19, scale = 4)
    private BigDecimal principalPart = BigDecimal.ZERO;

    @Column(name = "interest_part", nullable = false, precision = 19, scale = 4)
    private BigDecimal interestPart = BigDecimal.ZERO;

    @Column(name = "total_emi", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalEmi = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private LoanInstallmentStatus status = LoanInstallmentStatus.PENDING;

    @Column(name = "payroll_run_item_id")
    private Long payrollRunItemId;

    @Column(name = "skip_reason", length = 255)
    private String skipReason;
}
