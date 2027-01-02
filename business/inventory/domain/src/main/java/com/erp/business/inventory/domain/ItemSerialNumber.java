package com.erp.business.inventory.domain;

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
 * Serialized unit record for items with warranty / unit-level traceability.
 */
@Entity
@Table(
        name = "item_serial_numbers",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_item_serial_unique",
                columnNames = {"tenant_id", "company_id", "item_id", "serial_number"}
        ),
        indexes = {
                @Index(name = "idx_item_serial_numbers_lookup", columnList = "tenant_id, company_id, item_id, status")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
public class ItemSerialNumber extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;
    private static final int COST_SCALE = 4;

    @NotNull
    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @NotNull
    @Column(name = "item_id", nullable = false)
    private Long itemId;

    @NotBlank
    @Column(name = "serial_number", nullable = false, length = 120)
    private String serialNumber;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    @Builder.Default
    private ItemSerialStatus status = ItemSerialStatus.IN_STOCK;

    @NotNull
    @Column(name = "unit_cost", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal unitCost = BigDecimal.ZERO.setScale(COST_SCALE);

    @Column(name = "purchase_invoice_id")
    private Long purchaseInvoiceId;

    @Column(name = "sales_invoice_id")
    private Long salesInvoiceId;

    @Column(name = "sold_at")
    private LocalDate soldAt;

    @Column(name = "warranty_until")
    private LocalDate warrantyUntil;

    public static ItemSerialNumber receive(Long tenantId, Long companyId, Long branchId, Long itemId,
                                           String serialNumber, BigDecimal unitCost, Long purchaseInvoiceId) {
        if (serialNumber == null || serialNumber.isBlank()) {
            throw new IllegalArgumentException("Serial number is required");
        }
        if (branchId == null || branchId <= 0) {
            throw new IllegalArgumentException("Branch id must be a positive number for serial tracking");
        }
        ItemSerialNumber entity = ItemSerialNumber.builder()
                .branchId(branchId)
                .itemId(itemId)
                .serialNumber(serialNumber.trim())
                .status(ItemSerialStatus.IN_STOCK)
                .unitCost(unitCost != null ? unitCost.setScale(COST_SCALE, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(COST_SCALE))
                .purchaseInvoiceId(purchaseInvoiceId)
                .build();
        entity.assignScope(tenantId, companyId);
        return entity;
    }

    public LocalDate markSold(Long salesInvoiceId, LocalDate soldAt, Integer warrantyMonths) {
        if (this.status != ItemSerialStatus.IN_STOCK) {
            throw new IllegalStateException("Serial number " + serialNumber + " is not IN_STOCK (status=" + status + ")");
        }
        LocalDate effectiveSoldAt = soldAt != null ? soldAt : LocalDate.now();
        this.status = ItemSerialStatus.SOLD;
        this.salesInvoiceId = salesInvoiceId;
        this.soldAt = effectiveSoldAt;
        if (warrantyMonths != null && warrantyMonths > 0) {
            this.warrantyUntil = effectiveSoldAt.plusMonths(warrantyMonths);
        } else {
            this.warrantyUntil = null;
        }
        return this.warrantyUntil;
    }

    public void releaseToStock() {
        if (this.status == ItemSerialStatus.SOLD) {
            this.status = ItemSerialStatus.IN_STOCK;
            this.salesInvoiceId = null;
            this.soldAt = null;
            this.warrantyUntil = null;
        }
    }

    public void markWrittenOff() {
        this.status = ItemSerialStatus.WRITTEN_OFF;
    }
}
