package com.erp.business.fuel.domain;

import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import com.erp.platform.data.entity.BranchScopeType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Tank dip reading, initially DRAFT and POSTED once an adjustment (if any) is posted.
 */
@Entity
@Table(
        name = "fuel_tank_dips",
        indexes = {
                @Index(name = "idx_fuel_tank_dips_tank_date", columnList = "tenant_id, company_id, tank_id, dip_date"),
                @Index(name = "idx_fuel_tank_dips_branch", columnList = "tenant_id, company_id, branch_id, dip_date")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class FuelTankDip extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @jakarta.validation.constraints.NotNull
    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @jakarta.validation.constraints.NotNull
    @Column(name = "fiscal_year_id", nullable = false)
    private Long fiscalYearId;

    @jakarta.validation.constraints.NotNull
    @Column(name = "tank_id", nullable = false)
    private Long tankId;

    @jakarta.validation.constraints.NotNull
    @Column(name = "dip_date", nullable = false)
    private LocalDate dipDate;

    @jakarta.validation.constraints.NotNull
    @Column(name = "dip_mm", precision = 12, scale = 2, nullable = false)
    private BigDecimal dipMm;

    @jakarta.validation.constraints.NotNull
    @Column(name = "physical_liters", precision = 18, scale = 3, nullable = false)
    private BigDecimal physicalLiters;

    @jakarta.validation.constraints.NotNull
    @Column(name = "book_liters", precision = 18, scale = 3, nullable = false)
    private BigDecimal bookLiters;

    @jakarta.validation.constraints.NotNull
    @Column(name = "variance_liters", precision = 18, scale = 3, nullable = false)
    private BigDecimal varianceLiters;

    @Column(name = "water_level_mm", precision = 12, scale = 2)
    private BigDecimal waterLevelMm;

    @Column(name = "temperature_c", precision = 8, scale = 2)
    private BigDecimal temperatureC;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private FuelDipStatus status = FuelDipStatus.DRAFT;

    @Column(name = "stock_adjustment_id")
    private Long stockAdjustmentId;

    public static FuelTankDip record(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            Long tankId,
            LocalDate dipDate,
            BigDecimal dipMm,
            BigDecimal physicalLiters,
            BigDecimal bookLiters,
            BigDecimal waterLevelMm,
            BigDecimal temperatureC,
            String notes
    ) {
        BigDecimal physical3 = scale3(physicalLiters);
        BigDecimal book3 = scale3(bookLiters);
        BigDecimal variance3 = physical3.subtract(book3).setScale(3, RoundingMode.HALF_UP);

        FuelTankDip dip = FuelTankDip.builder()
                .branchId(Objects.requireNonNull(branchId, "branchId is required"))
                .fiscalYearId(Objects.requireNonNull(fiscalYearId, "fiscalYearId is required"))
                .tankId(Objects.requireNonNull(tankId, "tankId is required"))
                .dipDate(dipDate != null ? dipDate : LocalDate.now())
                .dipMm(Objects.requireNonNull(dipMm, "dipMm is required").setScale(2, RoundingMode.HALF_UP))
                .physicalLiters(physical3)
                .bookLiters(book3)
                .varianceLiters(variance3)
                .waterLevelMm(waterLevelMm != null ? waterLevelMm.setScale(2, RoundingMode.HALF_UP) : null)
                .temperatureC(temperatureC != null ? temperatureC.setScale(2, RoundingMode.HALF_UP) : null)
                .notes(trimOrNull(notes))
                .status(FuelDipStatus.DRAFT)
                .build();
        dip.assignScope(tenantId, companyId);
        return dip;
    }

    public void markPosted(Long stockAdjustmentId) {
        if (this.status == FuelDipStatus.POSTED) {
            throw new IllegalStateException("Tank dip is already posted");
        }
        this.status = FuelDipStatus.POSTED;
        this.stockAdjustmentId = stockAdjustmentId;
    }

    private static String trimOrNull(String value) {
        return value != null && !value.isBlank() ? value.trim() : null;
    }

    private static BigDecimal scale3(BigDecimal value) {
        return value != null ? value.setScale(3, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);
    }

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_REQUIRED;
    }
}