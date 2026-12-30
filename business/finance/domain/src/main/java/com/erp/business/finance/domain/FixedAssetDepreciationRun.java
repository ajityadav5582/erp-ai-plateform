package com.erp.business.finance.domain;

import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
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
        name = "fixed_asset_depreciation_runs",
        indexes = {
                @Index(name = "idx_fixed_asset_dep_runs_scope_fy", columnList = "tenant_id, company_id, fiscal_year_id, status")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class FixedAssetDepreciationRun extends TenantScopedEntity<Long> implements BranchScoped {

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

    @Column(name = "fiscal_year_code", length = 32)
    private String fiscalYearCode;

    @NotNull
    @Column(name = "asset_id", nullable = false)
    private Long assetId;

    @NotNull
    @Column(name = "period_end_date", nullable = false)
    private LocalDate periodEndDate;

    @NotNull
    @Column(name = "depreciation_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal depreciationAmount;

    @NotNull
    @Column(name = "opening_wdv", nullable = false, precision = 19, scale = 4)
    private BigDecimal openingWdv;

    @NotNull
    @Column(name = "closing_wdv", nullable = false, precision = 19, scale = 4)
    private BigDecimal closingWdv;

    @Column(name = "voucher_id")
    private Long voucherId;

    @Column(name = "voucher_number", length = 40)
    private String voucherNumber;

    @Column(name = "reversal_voucher_id")
    private Long reversalVoucherId;

    @NotNull
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DepreciationRunStatus status = DepreciationRunStatus.POSTED;

    public static FixedAssetDepreciationRun create(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            String fiscalYearCode,
            Long assetId,
            LocalDate periodEndDate,
            BigDecimal depreciationAmount,
            BigDecimal openingWdv,
            BigDecimal closingWdv,
            Long voucherId,
            String voucherNumber,
            String actor
    ) {
        String resolvedActor = (actor != null && !actor.isBlank()) ? actor.trim() : "system";
        FixedAssetDepreciationRun run = FixedAssetDepreciationRun.builder()
                .branchId(branchId)
                .fiscalYearId(fiscalYearId != null ? fiscalYearId : 0L)
                .fiscalYearCode(fiscalYearCode)
                .assetId(assetId)
                .periodEndDate(periodEndDate != null ? periodEndDate : LocalDate.now())
                .depreciationAmount(scaleAmount(depreciationAmount))
                .openingWdv(scaleAmount(openingWdv))
                .closingWdv(scaleAmount(closingWdv))
                .voucherId(voucherId)
                .voucherNumber(voucherNumber)
                .status(DepreciationRunStatus.POSTED)
                .build();
        run.assignScope(tenantId, companyId);
        run.setCreatedBy(resolvedActor);
        run.setUpdatedBy(resolvedActor);
        return run;
    }

    public void markReversed(Long reversalVoucherId, String actor) {
        if (this.status == DepreciationRunStatus.REVERSED) {
            throw new IllegalStateException("Depreciation run is already reversed");
        }
        this.status = DepreciationRunStatus.REVERSED;
        this.reversalVoucherId = reversalVoucherId;
        if (actor != null && !actor.isBlank()) {
            this.setUpdatedBy(actor.trim());
        }
    }

    private static BigDecimal scaleAmount(BigDecimal val) {
        return (val != null ? val : BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
    }
}
