package com.erp.business.hr.infrastructure.persistence.entity;

import com.erp.business.hr.application.model.HrEnums.PayrollRunStatus;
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
@Table(name = "payroll_runs")
@Getter
@Setter
public class PayrollRunEntity extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_OPTIONAL;
    }

    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "fiscal_year_id")
    private Long fiscalYearId;

    @Column(name = "bs_year", nullable = false)
    private int bsYear;

    @Column(name = "bs_month", nullable = false)
    private int bsMonth;

    @Column(name = "run_number", nullable = false, length = 40)
    private String runNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PayrollRunStatus status = PayrollRunStatus.DRAFT;

    @Column(name = "total_gross", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalGross = BigDecimal.ZERO;

    @Column(name = "total_deductions", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalDeductions = BigDecimal.ZERO;

    @Column(name = "total_employer_ssf", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalEmployerSsf = BigDecimal.ZERO;

    @Column(name = "total_tds", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalTds = BigDecimal.ZERO;

    @Column(name = "total_net", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalNet = BigDecimal.ZERO;

    @Column(name = "accrual_jv_ref", length = 64)
    private String accrualJvRef;

    @Column(name = "disbursement_jv_ref", length = 64)
    private String disbursementJvRef;

    @Column(name = "approved_by", length = 255)
    private String approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "disbursed_by", length = 255)
    private String disbursedBy;

    @Column(name = "disbursed_at")
    private Instant disbursedAt;
}
