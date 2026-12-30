package com.erp.business.finance.domain.loan;

import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
        name = "loan_rate_history",
        indexes = {
                @Index(name = "idx_loan_rate_history_scope_loan", columnList = "tenant_id, company_id, loan_id, effective_date")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class LoanRateHistory extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_OPTIONAL;
    }

    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "fiscal_year_id")
    private Long fiscalYearId;

    @NotNull
    @Column(name = "loan_id", nullable = false)
    private Long loanId;

    @NotNull
    @Column(name = "effective_date", nullable = false)
    private LocalDate effectiveDate;

    @NotNull
    @Builder.Default
    @Column(name = "base_rate", nullable = false, precision = 8, scale = 4)
    private BigDecimal baseRate = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @NotNull
    @Builder.Default
    @Column(name = "premium_rate", nullable = false, precision = 8, scale = 4)
    private BigDecimal premiumRate = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @NotNull
    @Column(name = "annual_interest_rate", nullable = false, precision = 8, scale = 4)
    private BigDecimal annualInterestRate;

    @Column(name = "recalculated_emi", precision = 19, scale = 2)
    private BigDecimal recalculatedEmi;

    @Size(max = 300)
    @Column(name = "reason", length = 300)
    private String reason;

    public static LoanRateHistory create(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            Long loanId,
            LocalDate effectiveDate,
            BigDecimal baseRate,
            BigDecimal premiumRate,
            BigDecimal annualInterestRate,
            BigDecimal recalculatedEmi,
            String reason,
            String actor
    ) {
        String resolvedActor = (actor != null && !actor.isBlank()) ? actor.trim() : "system";
        LoanRateHistory entry = LoanRateHistory.builder()
                .branchId(branchId)
                .fiscalYearId(fiscalYearId)
                .loanId(loanId)
                .effectiveDate(effectiveDate)
                .baseRate((baseRate != null ? baseRate : BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP))
                .premiumRate((premiumRate != null ? premiumRate : BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP))
                .annualInterestRate((annualInterestRate != null ? annualInterestRate : BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP))
                .recalculatedEmi(recalculatedEmi != null ? recalculatedEmi.setScale(2, RoundingMode.HALF_UP) : null)
                .reason(reason != null && !reason.isBlank() ? reason.trim() : null)
                .build();
        entry.assignScope(tenantId, companyId);
        entry.setCreatedBy(resolvedActor);
        entry.setUpdatedBy(resolvedActor);
        return entry;
    }
}
