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
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Petrol pump attendant shift header aggregating nozzle meter readings, tender collections,
 * and vehicle credit slips.
 */
@Entity
@Table(
        name = "fuel_meter_shifts",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_fuel_meter_shifts_number",
                        columnNames = {"tenant_id", "company_id", "shift_number"}
                )
        },
        indexes = {
                @Index(name = "idx_fuel_meter_shifts_scope", columnList = "tenant_id, company_id, branch_id, shift_date"),
                @Index(name = "idx_fuel_meter_shifts_fy", columnList = "tenant_id, company_id, fiscal_year_id, branch_id, shift_date")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class FuelMeterShift extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @NotNull
    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @NotNull
    @Column(name = "fiscal_year_id", nullable = false)
    private Long fiscalYearId;

    @NotBlank
    @Size(max = 60)
    @Column(name = "shift_number", nullable = false, length = 60)
    private String shiftNumber;

    @NotNull
    @Column(name = "shift_date", nullable = false)
    private LocalDate shiftDate;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "shift_name", nullable = false, length = 20)
    private FuelShiftName shiftName;

    @Size(max = 150)
    @Column(name = "attendant_name", length = 150)
    private String attendantName;

    @Column(name = "cashier_user_id")
    private Long cashierUserId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private FuelShiftStatus status = FuelShiftStatus.OPEN;

    @NotNull
    @Column(name = "total_gross_liters", nullable = false, precision = 18, scale = 3)
    @Builder.Default
    private BigDecimal totalGrossLiters = BigDecimal.ZERO;

    @NotNull
    @Column(name = "total_testing_liters", nullable = false, precision = 18, scale = 3)
    @Builder.Default
    private BigDecimal totalTestingLiters = BigDecimal.ZERO;

    @NotNull
    @Column(name = "total_net_liters", nullable = false, precision = 18, scale = 3)
    @Builder.Default
    private BigDecimal totalNetLiters = BigDecimal.ZERO;

    @NotNull
    @Column(name = "total_sales_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal totalSalesAmount = BigDecimal.ZERO;

    @NotNull
    @Column(name = "total_cash_collected", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal totalCashCollected = BigDecimal.ZERO;

    @NotNull
    @Column(name = "total_digital_collected", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal totalDigitalCollected = BigDecimal.ZERO;

    @NotNull
    @Column(name = "total_credit_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal totalCreditAmount = BigDecimal.ZERO;

    @NotNull
    @Column(name = "cash_short_over", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal cashShortOver = BigDecimal.ZERO;

    @NotNull
    @Column(name = "walk_in_invoiced", nullable = false)
    @Builder.Default
    private Boolean walkInInvoiced = false;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_REQUIRED;
    }

    public static FuelMeterShift open(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            String shiftNumber,
            LocalDate shiftDate,
            FuelShiftName shiftName,
            String attendantName,
            Long cashierUserId,
            String notes
    ) {
        FuelMeterShift shift = FuelMeterShift.builder()
                .branchId(Objects.requireNonNull(branchId, "branchId is required"))
                .fiscalYearId(Objects.requireNonNull(fiscalYearId, "fiscalYearId is required"))
                .shiftNumber(Objects.requireNonNull(shiftNumber, "shiftNumber is required").trim())
                .shiftDate(shiftDate != null ? shiftDate : LocalDate.now())
                .shiftName(shiftName != null ? shiftName : FuelShiftName.MORNING)
                .attendantName(attendantName != null && !attendantName.isBlank() ? attendantName.trim() : null)
                .cashierUserId(cashierUserId)
                .status(FuelShiftStatus.OPEN)
                .notes(notes != null && !notes.isBlank() ? notes.trim() : null)
                .build();
        shift.assignScope(tenantId, companyId);
        return shift;
    }

    public void updateMeterAndCreditTotals(
            BigDecimal grossLiters,
            BigDecimal testingLiters,
            BigDecimal netLiters,
            BigDecimal salesAmount,
            BigDecimal creditAmount
    ) {
        this.totalGrossLiters = scale3(grossLiters);
        this.totalTestingLiters = scale3(testingLiters);
        this.totalNetLiters = scale3(netLiters);
        this.totalSalesAmount = scale4(salesAmount);
        this.totalCreditAmount = scale4(creditAmount);
        recomputeShortOver();
    }

    public void closeAndPost(
            BigDecimal cashCollected,
            BigDecimal digitalCollected,
            String closingNotes
    ) {
        if (this.status != FuelShiftStatus.OPEN) {
            throw new IllegalStateException("Only OPEN fuel shifts can be closed");
        }
        this.totalCashCollected = scale4(cashCollected);
        this.totalDigitalCollected = scale4(digitalCollected);
        if (closingNotes != null && !closingNotes.isBlank()) {
            this.notes = closingNotes.trim();
        }
        recomputeShortOver();
        this.status = FuelShiftStatus.POSTED;
        this.closedAt = Instant.now();
    }

    public void recomputeShortOver() {
        BigDecimal totalAccounted = scale4(this.totalCashCollected)
                .add(scale4(this.totalDigitalCollected))
                .add(scale4(this.totalCreditAmount));
        this.cashShortOver = totalAccounted.subtract(scale4(this.totalSalesAmount)).setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale3(BigDecimal value) {
        return value != null ? value.setScale(3, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale4(BigDecimal value) {
        return value != null ? value.setScale(4, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    }
}

