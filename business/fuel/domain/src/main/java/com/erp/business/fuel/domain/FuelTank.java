package com.erp.business.fuel.domain;

import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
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
import java.time.Instant;
import java.util.Objects;

/**
 * Fuel tank with its book balance and last dip snapshot.
 */
@Entity
@Table(
        name = "fuel_tanks",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_fuel_tanks_code",
                        columnNames = {"tenant_id", "company_id", "branch_id", "code"}
                )
        },
        indexes = {
                @Index(name = "idx_fuel_tanks_scope", columnList = "tenant_id, company_id, branch_id"),
                @Index(name = "idx_fuel_tanks_fuel_item", columnList = "fuel_item_id")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class FuelTank extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @jakarta.validation.constraints.NotNull
    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @jakarta.validation.constraints.NotBlank
    @Column(name = "code", nullable = false, length = 40)
    private String code;

    @jakarta.validation.constraints.NotBlank
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @jakarta.validation.constraints.NotNull
    @Column(name = "fuel_item_id", nullable = false)
    private Long fuelItemId;

    @jakarta.validation.constraints.NotNull
    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "capacity_liters", precision = 18, scale = 3)
    private BigDecimal capacityLiters;

    @Column(name = "current_book_liters", precision = 18, scale = 3)
    private BigDecimal currentBookLiters;

    @Column(name = "last_dip_mm", precision = 12, scale = 2)
    private BigDecimal lastDipMm;

    @Column(name = "last_dip_liters", precision = 18, scale = 3)
    private BigDecimal lastDipLiters;

    @Column(name = "last_dip_at")
    private Instant lastDipAt;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    public static FuelTank create(
            Long tenantId,
            Long companyId,
            Long branchId,
            String code,
            String name,
            Long fuelItemId,
            Long warehouseId,
            BigDecimal capacityLiters,
            BigDecimal currentBookLiters
    ) {
        FuelTank tank = FuelTank.builder()
                .branchId(Objects.requireNonNull(branchId, "branchId is required"))
                .code(Objects.requireNonNull(code, "code is required").trim().toUpperCase())
                .name(Objects.requireNonNull(name, "name is required").trim())
                .fuelItemId(Objects.requireNonNull(fuelItemId, "fuelItemId is required"))
                .warehouseId(Objects.requireNonNull(warehouseId, "warehouseId is required"))
                .capacityLiters(scale3(capacityLiters))
                .currentBookLiters(scale3(currentBookLiters))
                .isActive(true)
                .build();
        tank.assignScope(tenantId, companyId);
        return tank;
    }

    public void updateDetails(
            String name,
            Long fuelItemId,
            Long warehouseId,
            BigDecimal capacityLiters,
            Boolean isActive
    ) {
        this.name = Objects.requireNonNull(name, "name is required").trim();
        this.fuelItemId = Objects.requireNonNull(fuelItemId, "fuelItemId is required");
        this.warehouseId = Objects.requireNonNull(warehouseId, "warehouseId is required");
        if (capacityLiters != null) {
            this.capacityLiters = scale3(capacityLiters);
        }
        if (isActive != null) {
            this.isActive = isActive;
        }
    }

    public void recordDipSnapshot(
            BigDecimal lastDipMm,
            BigDecimal lastDipLiters,
            BigDecimal currentBookLiters,
            Instant observedAt
    ) {
        this.lastDipMm = lastDipMm != null ? lastDipMm.setScale(2, RoundingMode.HALF_UP) : null;
        this.lastDipLiters = scale3(lastDipLiters);
        this.currentBookLiters = scale3(currentBookLiters);
        this.lastDipAt = observedAt != null ? observedAt : Instant.now();
    }

    public void updateBookLiters(BigDecimal currentBookLiters) {
        this.currentBookLiters = scale3(currentBookLiters);
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value != null ? value.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale3(BigDecimal value) {
        return value != null ? value.setScale(3, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);
    }

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_REQUIRED;
    }
}