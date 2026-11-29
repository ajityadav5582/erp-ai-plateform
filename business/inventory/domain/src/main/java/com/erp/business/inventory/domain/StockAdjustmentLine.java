package com.erp.business.inventory.domain;

import com.erp.business.inventory.shared.domain.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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

@Entity
@Table(
        name = "stock_adjustment_lines",
        indexes = {
                @Index(name = "idx_sal_tenant_company_adj", columnList = "tenant_id, company_id, stock_adjustment_id"),
                @Index(name = "idx_sal_tenant_company_item", columnList = "tenant_id, company_id, item_id")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true, exclude = "stockAdjustment")
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class StockAdjustmentLine extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;
    private static final int MONEY_SCALE = 4;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stock_adjustment_id", nullable = false)
    private StockAdjustment stockAdjustment;

    @NotNull(message = "Item ID is required")
    @Column(name = "item_id", nullable = false)
    private Long itemId;

    @NotNull(message = "Unit ID is required")
    @Column(name = "unit_id", nullable = false)
    private Long unitId;

    @NotNull(message = "Adjustment type is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "adjustment_type", nullable = false, length = 20)
    private AdjustmentType adjustmentType;

    @NotNull(message = "Quantity is required")
    @Column(name = "quantity", nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @Builder.Default
    @Column(name = "unit_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitCost = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    @Builder.Default
    @Column(name = "line_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal lineTotal = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    @Column(name = "notes", length = 255)
    private String notes;

    public static StockAdjustmentLine of(Long itemId, Long unitId, AdjustmentType type,
                                         BigDecimal quantity, BigDecimal unitCost, String notes) {
        BigDecimal qty = quantity != null ? quantity.setScale(MONEY_SCALE, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal cost = unitCost != null ? unitCost.setScale(MONEY_SCALE, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal total = qty.multiply(cost).setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        return StockAdjustmentLine.builder()
                .itemId(itemId)
                .unitId(unitId)
                .adjustmentType(type)
                .quantity(qty)
                .unitCost(cost)
                .lineTotal(total)
                .notes(notes)
                .build();
    }
}

