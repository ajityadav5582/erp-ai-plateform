package com.erp.business.finance.domain;

import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(
        name = "fixed_assets",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_fixed_assets_code", columnNames = {"tenant_id", "company_id", "asset_code"})
        },
        indexes = {
                @Index(name = "idx_fixed_assets_tenant_company", columnList = "tenant_id, company_id"),
                @Index(name = "idx_fixed_assets_pool", columnList = "tenant_id, company_id, depreciation_pool"),
                @Index(name = "idx_fixed_assets_branch", columnList = "tenant_id, company_id, branch_id")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class FixedAsset extends TenantScopedEntity<Long> implements BranchScoped {

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_REQUIRED;
    }


    private static final long serialVersionUID = 1L;

    @Column(name = "branch_id")
    private Long branchId;

    @NotBlank(message = "Asset code is required")
    @Size(max = 50)
    @Column(name = "asset_code", nullable = false, length = 50)
    private String assetCode;

    @NotBlank(message = "Asset name is required")
    @Size(max = 255)
    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "depreciation_pool", nullable = false, length = 10)
    private DepreciationPool depreciationPool;

    @NotNull(message = "Purchase date is required")
    @Column(name = "purchase_date", nullable = false)
    private LocalDate purchaseDate;

    @Column(name = "purchase_date_np", length = 20)
    private String purchaseDateNp;

    @Column(name = "placed_in_service_date")
    private LocalDate placedInServiceDate;

    @Column(name = "placed_in_service_date_np", length = 20)
    private String placedInServiceDateNp;

    @NotNull(message = "Original cost is required")
    @Column(name = "original_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal originalCost;

    @NotNull
    @Column(name = "salvage_value", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal salvageValue = BigDecimal.ZERO;

    @NotNull
    @Column(name = "opening_wdv", nullable = false, precision = 19, scale = 4)
    private BigDecimal openingWdv;

    @NotNull
    @Column(name = "current_wdv", nullable = false, precision = 19, scale = 4)
    private BigDecimal currentWdv;

    @NotNull
    @Column(name = "accumulated_depreciation", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal accumulatedDepreciation = BigDecimal.ZERO;

    @NotNull
    @Column(name = "depreciation_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal depreciationRate;

    @Column(name = "useful_life_years")
    private Integer usefulLifeYears;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private FixedAssetStatus status = FixedAssetStatus.ACTIVE;

    @Column(name = "disposal_date")
    private LocalDate disposalDate;

    @Column(name = "disposal_proceeds", precision = 19, scale = 4)
    private BigDecimal disposalProceeds;

    @Column(name = "disposal_notes", columnDefinition = "TEXT")
    private String disposalNotes;

    public static FixedAsset create(
            Long tenantId,
            Long companyId,
            Long branchId,
            String assetCode,
            String name,
            String description,
            DepreciationPool pool,
            LocalDate purchaseDate,
            BigDecimal originalCost,
            BigDecimal salvageValue,
            Integer usefulLifeYears
    ) {
        LocalDate date = purchaseDate != null ? purchaseDate : LocalDate.now();
        String npDate = NepaliDateConverter.format(date);
        BigDecimal cost = originalCost != null ? originalCost : BigDecimal.ZERO;
        BigDecimal salvage = salvageValue != null ? salvageValue : BigDecimal.ZERO;

        BigDecimal rate = pool.getDefaultRate();
        if (pool == DepreciationPool.BLOCK_E && usefulLifeYears != null && usefulLifeYears > 0) {
            rate = BigDecimal.ONE.divide(BigDecimal.valueOf(usefulLifeYears), 4, java.math.RoundingMode.HALF_UP);
        }

        FixedAsset asset = FixedAsset.builder()
                .branchId(branchId)
                .assetCode(assetCode != null ? assetCode.trim().toUpperCase() : null)
                .name(name != null ? name.trim() : null)
                .description(description)
                .depreciationPool(pool)
                .purchaseDate(date)
                .purchaseDateNp(npDate)
                .placedInServiceDate(date)
                .placedInServiceDateNp(npDate)
                .originalCost(cost)
                .salvageValue(salvage)
                .openingWdv(cost)
                .currentWdv(cost)
                .accumulatedDepreciation(BigDecimal.ZERO)
                .depreciationRate(rate)
                .usefulLifeYears(usefulLifeYears)
                .status(FixedAssetStatus.ACTIVE)
                .build();
        asset.assignScope(tenantId, companyId);
        return asset;
    }

    public void applyDepreciation(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) return;
        this.accumulatedDepreciation = this.accumulatedDepreciation.add(amount);
        this.currentWdv = this.currentWdv.subtract(amount);
        if (this.currentWdv.compareTo(BigDecimal.ZERO) < 0) {
            this.currentWdv = BigDecimal.ZERO;
        }
    }

    public void dispose(LocalDate date, BigDecimal proceeds, String notes) {
        this.status = FixedAssetStatus.DISPOSED;
        this.disposalDate = date != null ? date : LocalDate.now();
        this.disposalProceeds = proceeds != null ? proceeds : BigDecimal.ZERO;
        this.disposalNotes = notes;
    }
}

