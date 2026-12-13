package com.erp.business.pos.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * Persisted BOM ingredient consumption snapshot captured when a POS transaction
 * explodes a manufactured dish recipe. Guarantees idempotent deduction and exact
 * reversal on void or sales return even if the underlying recipe changes later.
 */
@Entity
@Table(
        name = "pos_recipe_consumptions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_pos_recipe_consumption_line_ing",
                        columnNames = {"tenant_id", "company_id", "pos_transaction_line_id", "ingredient_item_id"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_pos_recipe_consumptions_tx",
                        columnList = "tenant_id, company_id, branch_id, fiscal_year_id, pos_transaction_id"
                )
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class PosRecipeConsumption {

    private static final int QTY_SCALE = 6;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private Long tenantId;

    @NotNull
    @Column(name = "company_id", nullable = false, updatable = false)
    private Long companyId;

    @NotNull
    @Column(name = "branch_id", nullable = false, updatable = false)
    private Long branchId;

    @NotNull
    @Column(name = "fiscal_year_id", nullable = false, updatable = false)
    private Long fiscalYearId;

    @NotNull
    @Column(name = "warehouse_id", nullable = false, updatable = false)
    private Long warehouseId;

    @NotNull
    @Column(name = "pos_transaction_id", nullable = false, updatable = false)
    private Long posTransactionId;

    @NotNull
    @Column(name = "pos_transaction_line_id", nullable = false, updatable = false)
    private Long posTransactionLineId;

    @NotNull
    @Column(name = "finished_item_id", nullable = false, updatable = false)
    private Long finishedItemId;

    @NotNull
    @Column(name = "recipe_id", nullable = false, updatable = false)
    private Long recipeId;

    @NotNull
    @Column(name = "ingredient_item_id", nullable = false, updatable = false)
    private Long ingredientItemId;

    @NotNull
    @Column(name = "deducted_qty", nullable = false, precision = 19, scale = 6)
    private BigDecimal deductedQty;

    @NotNull
    @Column(name = "unit_id", nullable = false, updatable = false)
    private Long unitId;

    @NotNull
    @Column(name = "reversed_qty", nullable = false, precision = 19, scale = 6)
    @Builder.Default
    private BigDecimal reversedQty = BigDecimal.ZERO.setScale(QTY_SCALE, RoundingMode.HALF_UP);

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.reversedQty == null) {
            this.reversedQty = BigDecimal.ZERO.setScale(QTY_SCALE, RoundingMode.HALF_UP);
        }
    }

    public static PosRecipeConsumption record(Long tenantId,
                                              Long companyId,
                                              Long branchId,
                                              Long fiscalYearId,
                                              Long warehouseId,
                                              Long posTransactionId,
                                              Long posTransactionLineId,
                                              Long finishedItemId,
                                              Long recipeId,
                                              Long ingredientItemId,
                                              BigDecimal deductedQty,
                                              Long unitId) {
        return PosRecipeConsumption.builder()
                .tenantId(tenantId)
                .companyId(companyId)
                .branchId(branchId)
                .fiscalYearId(fiscalYearId)
                .warehouseId(warehouseId)
                .posTransactionId(posTransactionId)
                .posTransactionLineId(posTransactionLineId)
                .finishedItemId(finishedItemId)
                .recipeId(recipeId)
                .ingredientItemId(ingredientItemId)
                .deductedQty(deductedQty.setScale(QTY_SCALE, RoundingMode.HALF_UP))
                .unitId(unitId)
                .reversedQty(BigDecimal.ZERO.setScale(QTY_SCALE, RoundingMode.HALF_UP))
                .build();
    }

    public BigDecimal getRemainingReversibleQty() {
        BigDecimal deducted = this.deductedQty != null ? this.deductedQty : BigDecimal.ZERO;
        BigDecimal reversed = this.reversedQty != null ? this.reversedQty : BigDecimal.ZERO;
        BigDecimal diff = deducted.subtract(reversed);
        return diff.signum() > 0 ? diff.setScale(QTY_SCALE, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(QTY_SCALE, RoundingMode.HALF_UP);
    }

    public void addReversedQty(BigDecimal qty) {
        if (qty == null || qty.signum() <= 0) {
            return;
        }
        BigDecimal next = (this.reversedQty != null ? this.reversedQty : BigDecimal.ZERO).add(qty);
        if (this.deductedQty != null && next.compareTo(this.deductedQty) > 0) {
            next = this.deductedQty;
        }
        this.reversedQty = next.setScale(QTY_SCALE, RoundingMode.HALF_UP);
    }

    public void markFullyReversed() {
        this.reversedQty = this.deductedQty != null
                ? this.deductedQty.setScale(QTY_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(QTY_SCALE, RoundingMode.HALF_UP);
    }
}
