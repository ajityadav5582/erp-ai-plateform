package com.erp.business.inventory.domain;

import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * Per-branch inventory batch with optional manufacturing & expiry dates for FEFO picking.
 */
@Entity
@Table(
        name = "item_batches",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_item_batches_unique",
                columnNames = {"tenant_id", "company_id", "branch_id", "item_id", "batch_number"}
        ),
        indexes = {
                @Index(name = "idx_item_batches_fefo", columnList = "tenant_id, company_id, branch_id, item_id, expiry_date")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
public class ItemBatch extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;
    private static final int QTY_SCALE = 4;
    private static final int COST_SCALE = 4;

    @NotNull
    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @NotNull
    @Column(name = "item_id", nullable = false)
    private Long itemId;

    @NotBlank
    @Column(name = "batch_number", nullable = false, length = 100)
    private String batchNumber;

    @Column(name = "manufactured_date")
    private LocalDate manufacturedDate;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @NotNull
    @Column(name = "quantity_on_hand", nullable = false, precision = 18, scale = 4)
    @Builder.Default
    private BigDecimal quantityOnHand = BigDecimal.ZERO.setScale(QTY_SCALE);

    @NotNull
    @Column(name = "unit_cost", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal unitCost = BigDecimal.ZERO.setScale(COST_SCALE);

    public static ItemBatch create(Long tenantId, Long companyId, Long branchId, Long itemId,
                                   String batchNumber, LocalDate manufacturedDate, LocalDate expiryDate,
                                   BigDecimal quantity, BigDecimal unitCost) {
        if (batchNumber == null || batchNumber.isBlank()) {
            throw new IllegalArgumentException("Batch number is required");
        }
        if (branchId == null || branchId <= 0) {
            throw new IllegalArgumentException("Branch id must be a positive number for batch tracking");
        }
        ItemBatch batch = ItemBatch.builder()
                .branchId(branchId)
                .itemId(itemId)
                .batchNumber(batchNumber.trim())
                .manufacturedDate(manufacturedDate)
                .expiryDate(expiryDate)
                .quantityOnHand(quantity != null ? quantity.setScale(QTY_SCALE, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(QTY_SCALE))
                .unitCost(unitCost != null ? unitCost.setScale(COST_SCALE, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(COST_SCALE))
                .build();
        batch.assignScope(tenantId, companyId);
        return batch;
    }

    public void addQuantity(BigDecimal quantity, BigDecimal incomingCost, LocalDate manufacturedDate, LocalDate expiryDate) {
        if (quantity == null || quantity.signum() <= 0) {
            return;
        }
        BigDecimal currentQty = this.quantityOnHand != null ? this.quantityOnHand : BigDecimal.ZERO;
        BigDecimal newQty = currentQty.add(quantity).setScale(QTY_SCALE, RoundingMode.HALF_UP);
        if (incomingCost != null && incomingCost.signum() >= 0 && newQty.signum() > 0) {
            BigDecimal currentValue = currentQty.max(BigDecimal.ZERO).multiply(this.unitCost != null ? this.unitCost : BigDecimal.ZERO);
            BigDecimal incomingValue = quantity.multiply(incomingCost);
            this.unitCost = currentValue.add(incomingValue).divide(newQty, COST_SCALE, RoundingMode.HALF_UP);
        }
        this.quantityOnHand = newQty;
        if (manufacturedDate != null && this.manufacturedDate == null) {
            this.manufacturedDate = manufacturedDate;
        }
        if (expiryDate != null && this.expiryDate == null) {
            this.expiryDate = expiryDate;
        }
    }

    public void deductQuantity(BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0) {
            return;
        }
        BigDecimal currentQty = this.quantityOnHand != null ? this.quantityOnHand : BigDecimal.ZERO;
        BigDecimal remaining = currentQty.subtract(quantity);
        if (remaining.signum() < 0) {
            throw new IllegalStateException("Batch " + batchNumber + " has insufficient quantity");
        }
        this.quantityOnHand = remaining.setScale(QTY_SCALE, RoundingMode.HALF_UP);
    }

    public boolean isExpiredOn(LocalDate today) {
        return expiryDate != null && today != null && expiryDate.isBefore(today);
    }
}
