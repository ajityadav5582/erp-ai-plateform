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
import java.util.Objects;

/**
 * Fuel dispenser/nozzle linked to a tank and a fuel item.
 */
@Entity
@Table(
        name = "fuel_nozzles",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_fuel_nozzles_code",
                        columnNames = {"tenant_id", "company_id", "branch_id", "code"}
                )
        },
        indexes = {
                @Index(name = "idx_fuel_nozzles_scope", columnList = "tenant_id, company_id, branch_id, is_active")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class FuelNozzle extends TenantScopedEntity<Long> implements BranchScoped {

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

    @Column(name = "dispenser_name", length = 150)
    private String dispenserName;

    @jakarta.validation.constraints.NotNull
    @Column(name = "tank_id", nullable = false)
    private Long tankId;

    @jakarta.validation.constraints.NotNull
    @Column(name = "fuel_item_id", nullable = false)
    private Long fuelItemId;

    @Column(name = "current_meter_reading", precision = 18, scale = 3)
    @Builder.Default
    private BigDecimal currentMeterReading = BigDecimal.ZERO;

    @Column(name = "unit_price", precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    public static FuelNozzle create(
            Long tenantId,
            Long companyId,
            Long branchId,
            String code,
            String name,
            String dispenserName,
            Long tankId,
            Long fuelItemId,
            BigDecimal currentMeterReading,
            BigDecimal unitPrice
    ) {
        FuelNozzle nozzle = FuelNozzle.builder()
                .branchId(Objects.requireNonNull(branchId, "branchId is required"))
                .code(Objects.requireNonNull(code, "code is required").trim().toUpperCase())
                .name(Objects.requireNonNull(name, "name is required").trim())
                .dispenserName(trimOrNull(dispenserName))
                .tankId(Objects.requireNonNull(tankId, "tankId is required"))
                .fuelItemId(Objects.requireNonNull(fuelItemId, "fuelItemId is required"))
                .currentMeterReading(scale3(currentMeterReading))
                .unitPrice(scale2(unitPrice))
                .isActive(true)
                .build();
        nozzle.assignScope(tenantId, companyId);
        return nozzle;
    }

    public void updateDetails(
            String name,
            String dispenserName,
            Long tankId,
            Long fuelItemId,
            BigDecimal currentMeterReading,
            BigDecimal unitPrice,
            Boolean isActive
    ) {
        this.name = Objects.requireNonNull(name, "name is required").trim();
        this.dispenserName = trimOrNull(dispenserName);
        this.tankId = Objects.requireNonNull(tankId, "tankId is required");
        this.fuelItemId = Objects.requireNonNull(fuelItemId, "fuelItemId is required");
        if (currentMeterReading != null) {
            this.currentMeterReading = scale3(currentMeterReading);
        }
        if (unitPrice != null) {
            this.unitPrice = scale2(unitPrice);
        }
        if (isActive != null) {
            this.isActive = isActive;
        }
    }

    public void advanceMeterReading(BigDecimal reading) {
        if (reading == null) {
            return;
        }
        if (reading.compareTo(currentMeterReading) < 0) {
            throw new IllegalArgumentException(
                    "Meter reading cannot decrease: " + reading.toPlainString()
                            + " -> " + currentMeterReading.toPlainString()
            );
        }
        this.currentMeterReading = scale3(reading);
    }

    private static String trimOrNull(String value) {
        return value != null && !value.isBlank() ? value.trim() : null;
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