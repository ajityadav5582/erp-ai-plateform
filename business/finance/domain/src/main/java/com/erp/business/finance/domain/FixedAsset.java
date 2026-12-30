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

    @NotNull
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "purchase_source", nullable = false, length = 32)
    private AssetPurchaseSource purchaseSource = AssetPurchaseSource.OPENING_BALANCE;

    @Column(name = "linked_purchase_bill_id")
    private Long linkedPurchaseBillId;

    @Column(name = "linked_loan_id")
    private Long linkedLoanId;

    @NotNull
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "book_depreciation_method", nullable = false, length = 16)
    private BookDepreciationMethod bookDepreciationMethod = BookDepreciationMethod.WDV;

    @Column(name = "book_depreciation_rate", precision = 5, scale = 2)
    private BigDecimal bookDepreciationRate;

    @Column(name = "in_use_date")
    private LocalDate inUseDate;

    @Column(name = "asset_account_id")
    private Long assetAccountId;

    @Column(name = "accumulated_dep_account_id")
    private Long accumulatedDepAccountId;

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
        return create(
                tenantId,
                companyId,
                branchId,
                assetCode,
                name,
                description,
                pool,
                purchaseDate,
                purchaseDate,
                originalCost,
                salvageValue,
                usefulLifeYears,
                AssetPurchaseSource.OPENING_BALANCE,
                null,
                null,
                BookDepreciationMethod.WDV,
                null,
                null,
                null
        );
    }

    public static FixedAsset create(
            Long tenantId,
            Long companyId,
            Long branchId,
            String assetCode,
            String name,
            String description,
            DepreciationPool pool,
            LocalDate purchaseDate,
            LocalDate inUseDate,
            BigDecimal originalCost,
            BigDecimal salvageValue,
            Integer usefulLifeYears,
            AssetPurchaseSource purchaseSource,
            Long linkedPurchaseBillId,
            Long linkedLoanId,
            BookDepreciationMethod bookDepreciationMethod,
            BigDecimal bookDepreciationRate,
            Long assetAccountId,
            Long accumulatedDepAccountId
    ) {
        LocalDate date = purchaseDate != null ? purchaseDate : LocalDate.now();
        LocalDate effectiveInUse = inUseDate != null ? inUseDate : date;
        String npDate = NepaliDateConverter.format(date);
        BigDecimal cost = originalCost != null ? originalCost : BigDecimal.ZERO;
        BigDecimal salvage = salvageValue != null ? salvageValue : BigDecimal.ZERO;

        BigDecimal rate = pool.getDefaultRate();
        if (pool == DepreciationPool.BLOCK_E && usefulLifeYears != null && usefulLifeYears > 0) {
            rate = BigDecimal.ONE.divide(BigDecimal.valueOf(usefulLifeYears), 4, java.math.RoundingMode.HALF_UP);
        }
        BigDecimal resolvedBookRate = bookDepreciationRate != null
                ? bookDepreciationRate.setScale(2, java.math.RoundingMode.HALF_UP)
                : rate.multiply(BigDecimal.valueOf(100)).setScale(2, java.math.RoundingMode.HALF_UP);

        FixedAsset asset = FixedAsset.builder()
                .branchId(branchId)
                .assetCode(assetCode != null ? assetCode.trim().toUpperCase() : null)
                .name(name != null ? name.trim() : null)
                .description(description)
                .depreciationPool(pool)
                .purchaseDate(date)
                .purchaseDateNp(npDate)
                .placedInServiceDate(effectiveInUse)
                .placedInServiceDateNp(NepaliDateConverter.format(effectiveInUse))
                .inUseDate(effectiveInUse)
                .originalCost(cost)
                .salvageValue(salvage)
                .openingWdv(cost)
                .currentWdv(cost)
                .accumulatedDepreciation(BigDecimal.ZERO)
                .depreciationRate(rate)
                .usefulLifeYears(usefulLifeYears)
                .purchaseSource(purchaseSource != null ? purchaseSource : AssetPurchaseSource.OPENING_BALANCE)
                .linkedPurchaseBillId(linkedPurchaseBillId)
                .linkedLoanId(linkedLoanId)
                .bookDepreciationMethod(bookDepreciationMethod != null ? bookDepreciationMethod : BookDepreciationMethod.WDV)
                .bookDepreciationRate(resolvedBookRate)
                .assetAccountId(assetAccountId)
                .accumulatedDepAccountId(accumulatedDepAccountId)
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

    public void reverseDepreciation(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) return;
        this.accumulatedDepreciation = this.accumulatedDepreciation.subtract(amount).max(BigDecimal.ZERO);
        this.currentWdv = this.currentWdv.add(amount);
        if (this.originalCost != null && this.currentWdv.compareTo(this.originalCost) > 0) {
            this.currentWdv = this.originalCost;
        }
    }

    public void updateMetadata(String name, String description, LocalDate inUseDate,
                               BookDepreciationMethod method, BigDecimal bookRate,
                               BigDecimal salvageValue, Integer usefulLifeYears) {
        if (this.status != FixedAssetStatus.ACTIVE) {
            throw new IllegalStateException("Cannot edit non-active fixed asset " + this.assetCode);
        }
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
        }
        this.description = description != null && !description.isBlank() ? description.trim() : null;
        if (inUseDate != null) {
            this.inUseDate = inUseDate;
            this.placedInServiceDate = inUseDate;
            this.placedInServiceDateNp = NepaliDateConverter.format(inUseDate);
        }
        if (method != null) {
            this.bookDepreciationMethod = method;
        }
        if (bookRate != null) {
            this.bookDepreciationRate = bookRate.setScale(2, java.math.RoundingMode.HALF_UP);
        }
        if (salvageValue != null) {
            this.salvageValue = salvageValue;
        }
        if (usefulLifeYears != null) {
            this.usefulLifeYears = usefulLifeYears;
        }
    }

    public void dispose(LocalDate date, BigDecimal proceeds, String notes) {
        this.status = FixedAssetStatus.DISPOSED;
        this.disposalDate = date != null ? date : LocalDate.now();
        this.disposalProceeds = proceeds != null ? proceeds : BigDecimal.ZERO;
        this.disposalNotes = notes;
    }
}

