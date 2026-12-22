package com.erp.business.fuel.domain;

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
import java.util.Objects;

@Entity
@Table(
        name = "fuel_nozzle_shift_readings",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_fuel_nozzle_shift_reading",
                        columnNames = {"shift_id", "nozzle_id"}
                )
        },
        indexes = {
                @Index(name = "idx_fuel_nozzle_shift_readings_scope", columnList = "tenant_id, company_id, branch_id")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class FuelNozzleShiftReading extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @NotNull
    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @NotNull
    @Column(name = "shift_id", nullable = false)
    private Long shiftId;

    @NotNull
    @Column(name = "nozzle_id", nullable = false)
    private Long nozzleId;

    @NotNull
    @Column(name = "opening_meter", nullable = false, precision = 18, scale = 3)
    private BigDecimal openingMeter;

    @Column(name = "closing_meter", precision = 18, scale = 3)
    private BigDecimal closingMeter;

    @NotNull
    @Column(name = "gross_liters", nullable = false, precision = 18, scale = 3)
    @Builder.Default
    private BigDecimal grossLiters = BigDecimal.ZERO;

    @NotNull
    @Column(name = "testing_liters", nullable = false, precision = 18, scale = 3)
    @Builder.Default
    private BigDecimal testingLiters = BigDecimal.ZERO;

    @NotNull
    @Column(name = "net_billable_liters", nullable = false, precision = 18, scale = 3)
    @Builder.Default
    private BigDecimal netBillableLiters = BigDecimal.ZERO;

    @NotNull
    @Column(name = "unit_price", nullable = false, precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @NotNull
    @Column(name = "sales_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal salesAmount = BigDecimal.ZERO;

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_REQUIRED;
    }

    public static FuelNozzleShiftReading initializeForShift(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long shiftId,
            Long nozzleId,
            BigDecimal openingMeter,
            BigDecimal unitPrice
    ) {
        FuelNozzleShiftReading reading = FuelNozzleShiftReading.builder()
                .branchId(Objects.requireNonNull(branchId, "branchId is required"))
                .shiftId(Objects.requireNonNull(shiftId, "shiftId is required"))
                .nozzleId(Objects.requireNonNull(nozzleId, "nozzleId is required"))
                .openingMeter(scale3(openingMeter))
                .unitPrice(scale2(unitPrice))
                .grossLiters(BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP))
                .testingLiters(BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP))
                .netBillableLiters(BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP))
                .salesAmount(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                .build();
        reading.assignScope(tenantId, companyId);
        return reading;
    }

    public void recordReading(BigDecimal closingMeter, BigDecimal testingLiters, BigDecimal overrideUnitPrice) {
        Objects.requireNonNull(closingMeter, "closingMeter is required");
        BigDecimal scaledClosing = scale3(closingMeter);
        if (scaledClosing.compareTo(this.openingMeter) < 0) {
            throw new IllegalArgumentException(
                    "Closing meter (" + scaledClosing + ") cannot be less than opening meter (" + this.openingMeter + ")");
        }
        BigDecimal scaledTesting = testingLiters != null ? scale3(testingLiters) : BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);
        if (scaledTesting.signum() < 0) {
            throw new IllegalArgumentException("Testing liters cannot be negative");
        }
        BigDecimal gross = scaledClosing.subtract(this.openingMeter).setScale(3, RoundingMode.HALF_UP);
        if (scaledTesting.compareTo(gross) > 0) {
            throw new IllegalArgumentException(
                    "Testing liters (" + scaledTesting + ") cannot exceed gross liters (" + gross + ")");
        }
        BigDecimal net = gross.subtract(scaledTesting).setScale(3, RoundingMode.HALF_UP);
        BigDecimal effectivePrice = overrideUnitPrice != null ? scale2(overrideUnitPrice) : this.unitPrice;
        BigDecimal amount = net.multiply(effectivePrice).setScale(4, RoundingMode.HALF_UP);

        this.closingMeter = scaledClosing;
        this.testingLiters = scaledTesting;
        this.grossLiters = gross;
        this.netBillableLiters = net;
        this.unitPrice = effectivePrice;
        this.salesAmount = amount;
    }

    public void updateUnitPrice(BigDecimal newUnitPrice) {
        BigDecimal effectivePrice = scale2(newUnitPrice);
        this.unitPrice = effectivePrice;
        BigDecimal net = this.netBillableLiters != null ? this.netBillableLiters : BigDecimal.ZERO;
        this.salesAmount = net.multiply(effectivePrice).setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value != null ? value.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale3(BigDecimal value) {
        return value != null ? value.setScale(3, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);
    }
}
