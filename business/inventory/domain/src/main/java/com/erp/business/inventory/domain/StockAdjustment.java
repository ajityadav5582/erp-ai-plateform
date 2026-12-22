package com.erp.business.inventory.domain;

import com.erp.platform.data.entity.TenantScopedEntity;
import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.BranchScopeType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "stock_adjustments",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_stock_adjustments_number",
                        columnNames = {"tenant_id", "company_id", "adjustment_number"}
                )
        },
        indexes = {
                @Index(name = "idx_stock_adj_tenant_company", columnList = "tenant_id, company_id"),
                @Index(name = "idx_stock_adj_warehouse", columnList = "tenant_id, company_id, warehouse_id, adjustment_date"),
                @Index(name = "idx_stock_adj_status", columnList = "tenant_id, company_id, status"),
                @Index(name = "idx_stock_adj_fy", columnList = "tenant_id, company_id, fiscal_year_id")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class StockAdjustment extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;
    private static final int MONEY_SCALE = 4;

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.WAREHOUSE_SCOPED;
    }

    @NotBlank(message = "Adjustment number is required")
    @Column(name = "adjustment_number", nullable = false, length = 40)
    private String adjustmentNumber;

    @Column(name = "fiscal_year_id")
    private Long fiscalYearId;

    @NotNull(message = "Warehouse is required")
    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @NotNull(message = "Adjustment date is required")
    @Column(name = "adjustment_date", nullable = false)
    private LocalDate adjustmentDate;

    @NotNull(message = "Reason is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 64)
    private StockAdjustmentReason reason;

    @NotNull(message = "Status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private StockAdjustmentStatus status = StockAdjustmentStatus.DRAFT;

    @Builder.Default
    @Column(name = "total_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalCost = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @OneToMany(mappedBy = "stockAdjustment", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    @SuppressWarnings("serial")
    private List<StockAdjustmentLine> lines = new ArrayList<>();

    @Column(name = "posted_at")
    private Instant postedAt;

    @Column(name = "posted_by", length = 100)
    private String postedBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by", length = 100)
    private String cancelledBy;

    public void addLine(StockAdjustmentLine line) {
        if (line != null) {
            this.lines.add(line);
            line.setStockAdjustment(this);
            recalculateTotal();
        }
    }

    public void recalculateTotal() {
        this.totalCost = lines.stream()
                .map(StockAdjustmentLine::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    public void post(String actor) {
        if (this.status != StockAdjustmentStatus.DRAFT) {
            throw new IllegalStateException("Only DRAFT adjustments can be posted");
        }
        if (this.lines.isEmpty()) {
            throw new IllegalStateException("Cannot post an adjustment with no line items");
        }
        this.status = StockAdjustmentStatus.POSTED;
        this.postedAt = Instant.now();
        this.postedBy = actor;
    }

    public void assignFiscalYear(Long fiscalYearId) {
        if (fiscalYearId != null) {
            this.fiscalYearId = fiscalYearId;
        }
    }

    public void cancel(String actor) {
        if (this.status == StockAdjustmentStatus.CANCELLED) {
            throw new IllegalStateException("Adjustment is already cancelled");
        }
        this.status = StockAdjustmentStatus.CANCELLED;
        this.cancelledAt = Instant.now();
        this.cancelledBy = actor;
    }
}
