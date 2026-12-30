package com.erp.business.finance.domain.loan;

import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

@Entity
@Table(
        name = "loan_year_end_accruals",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_loan_year_end_accrual_scope",
                        columnNames = {"tenant_id", "company_id", "loan_id", "fiscal_year_id"}
                )
        },
        indexes = {
                @Index(name = "idx_loan_year_end_accruals_scope_fy", columnList = "tenant_id, company_id, fiscal_year_id")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class LoanYearEndAccrual extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_OPTIONAL;
    }

    @Column(name = "branch_id")
    private Long branchId;

    @NotNull
    @Column(name = "fiscal_year_id", nullable = false)
    private Long fiscalYearId;

    @NotNull
    @Column(name = "loan_id", nullable = false)
    private Long loanId;

    @NotNull
    @Column(name = "from_date", nullable = false)
    private LocalDate fromDate;

    @NotNull
    @Column(name = "to_date", nullable = false)
    private LocalDate toDate;

    @NotNull
    @Column(name = "days_accrued", nullable = false)
    private Long daysAccrued;

    @NotNull
    @Column(name = "principal_base", nullable = false, precision = 19, scale = 2)
    private BigDecimal principalBase;

    @NotNull
    @Column(name = "annual_interest_rate", nullable = false, precision = 8, scale = 4)
    private BigDecimal annualInterestRate;

    @NotNull
    @Column(name = "accrued_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal accruedAmount;

    @Column(name = "accrual_voucher_id")
    private Long accrualVoucherId;

    @Column(name = "reversal_voucher_id")
    private Long reversalVoucherId;

    @NotNull
    @Column(name = "reversal_date", nullable = false)
    private LocalDate reversalDate;

    @NotNull
    @Builder.Default
    @Column(name = "status", nullable = false, length = 20)
    private String status = "BOOKED";

    public static LoanYearEndAccrual create(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            Long loanId,
            LocalDate fromDate,
            LocalDate toDate,
            long daysAccrued,
            BigDecimal principalBase,
            BigDecimal annualInterestRate,
            BigDecimal accruedAmount,
            Long accrualVoucherId,
            Long reversalVoucherId,
            LocalDate reversalDate,
            String actor
    ) {
        String resolvedActor = (actor != null && !actor.isBlank()) ? actor.trim() : "system";
        LoanYearEndAccrual accrual = LoanYearEndAccrual.builder()
                .branchId(branchId)
                .fiscalYearId(fiscalYearId)
                .loanId(loanId)
                .fromDate(fromDate)
                .toDate(toDate)
                .daysAccrued(daysAccrued)
                .principalBase((principalBase != null ? principalBase : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP))
                .annualInterestRate((annualInterestRate != null ? annualInterestRate : BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP))
                .accruedAmount((accruedAmount != null ? accruedAmount : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP))
                .accrualVoucherId(accrualVoucherId)
                .reversalVoucherId(reversalVoucherId)
                .reversalDate(reversalDate)
                .status("BOOKED")
                .build();
        accrual.assignScope(tenantId, companyId);
        accrual.setCreatedBy(resolvedActor);
        accrual.setUpdatedBy(resolvedActor);
        return accrual;
    }
}
