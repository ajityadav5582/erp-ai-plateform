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
 * Vehicle fuel credit slip issued against a meter shift.
 */
@Entity
@Table(
        name = "fuel_credit_slips",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_fuel_credit_slips_number",
                        columnNames = {"tenant_id", "company_id", "fiscal_year_id", "branch_id", "slip_no"}
                )
        },
        indexes = {
                @Index(name = "idx_fuel_credit_slips_shift", columnList = "tenant_id, company_id, shift_id"),
                @Index(name = "idx_fuel_credit_slips_invoice", columnList = "sales_invoice_id")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class FuelCreditSlip extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @jakarta.validation.constraints.NotNull
    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @jakarta.validation.constraints.NotNull
    @Column(name = "fiscal_year_id", nullable = false)
    private Long fiscalYearId;

    @jakarta.validation.constraints.NotNull
    @Column(name = "shift_id", nullable = false)
    private Long shiftId;

    @jakarta.validation.constraints.NotBlank
    @Column(name = "slip_no", nullable = false, length = 60)
    private String slipNo;

    @jakarta.validation.constraints.NotNull
    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @jakarta.validation.constraints.NotBlank
    @Column(name = "vehicle_no", nullable = false, length = 80)
    private String vehicleNo;

    @Column(name = "driver_name", length = 150)
    private String driverName;

    @jakarta.validation.constraints.NotNull
    @Column(name = "fuel_item_id", nullable = false)
    private Long fuelItemId;

    @Column(name = "liters", precision = 18, scale = 3)
    @Builder.Default
    private BigDecimal liters = BigDecimal.ZERO;

    @Column(name = "unit_price", precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(name = "amount", precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "sales_invoice_id")
    private Long salesInvoiceId;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    public static FuelCreditSlip create(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            Long shiftId,
            String slipNo,
            Long customerId,
            String vehicleNo,
            String driverName,
            Long fuelItemId,
            BigDecimal liters,
            BigDecimal unitPrice,
            BigDecimal amount,
            String notes
    ) {
        BigDecimal liters3 = scale3(liters);
        BigDecimal unitPrice2 = scale2(unitPrice);
        BigDecimal amount4 = (amount != null && amount.signum() > 0)
                ? amount.setScale(4, RoundingMode.HALF_UP)
                : liters3.multiply(unitPrice2).setScale(4, RoundingMode.HALF_UP);

        FuelCreditSlip slip = FuelCreditSlip.builder()
                .branchId(Objects.requireNonNull(branchId, "branchId is required"))
                .fiscalYearId(Objects.requireNonNull(fiscalYearId, "fiscalYearId is required"))
                .shiftId(Objects.requireNonNull(shiftId, "shiftId is required"))
                .slipNo(Objects.requireNonNull(slipNo, "slipNo is required").trim())
                .customerId(Objects.requireNonNull(customerId, "customerId is required"))
                .vehicleNo(Objects.requireNonNull(vehicleNo, "vehicleNo is required").trim())
                .driverName(trimOrNull(driverName))
                .fuelItemId(Objects.requireNonNull(fuelItemId, "fuelItemId is required"))
                .liters(liters3)
                .unitPrice(unitPrice2)
                .amount(amount4)
                .notes(trimOrNull(notes))
                .build();
        slip.assignScope(tenantId, companyId);
        return slip;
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