package com.erp.business.hr.infrastructure.persistence.entity;

import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "hr_attendance_summaries")
@Getter
@Setter
public class HrAttendanceSummaryEntity extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_OPTIONAL;
    }

    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "fiscal_year_id")
    private Long fiscalYearId;

    @Column(name = "bs_year", nullable = false)
    private int bsYear;

    @Column(name = "bs_month", nullable = false)
    private int bsMonth;

    @Column(name = "present_days", nullable = false, precision = 5, scale = 2)
    private BigDecimal presentDays = BigDecimal.ZERO;

    @Column(name = "paid_leave_days", nullable = false, precision = 5, scale = 2)
    private BigDecimal paidLeaveDays = BigDecimal.ZERO;

    @Column(name = "unpaid_leave_days", nullable = false, precision = 5, scale = 2)
    private BigDecimal unpaidLeaveDays = BigDecimal.ZERO;

    @Column(name = "overtime_hours", nullable = false, precision = 7, scale = 2)
    private BigDecimal overtimeHours = BigDecimal.ZERO;
}
