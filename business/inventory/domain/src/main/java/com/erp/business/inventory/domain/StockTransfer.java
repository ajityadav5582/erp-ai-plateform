package com.erp.business.inventory.domain;

import com.erp.platform.data.entity.TenantScopedEntity;
import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.BranchScopeType;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "stock_transfers",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_stock_transfers_number",
                        columnNames = {"tenant_id", "company_id", "transfer_number"}
                )
        },
        indexes = {
                @Index(name = "idx_stock_transfers_scope", columnList = "tenant_id, company_id"),
                @Index(name = "idx_stock_transfers_source", columnList = "tenant_id, company_id, source_warehouse_id"),
                @Index(name = "idx_stock_transfers_dest", columnList = "tenant_id, company_id, destination_warehouse_id"),
                @Index(name = "idx_stock_transfers_status", columnList = "tenant_id, company_id, status"),
                @Index(name = "idx_stock_transfers_fy", columnList = "tenant_id, company_id, fiscal_year_id")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class StockTransfer extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.WAREHOUSE_SCOPED;
    }

    @NotBlank(message = "Transfer number is required")
    @Column(name = "transfer_number", nullable = false, length = 64)
    private String transferNumber;

    @Column(name = "fiscal_year_id")
    private Long fiscalYearId;

    @NotNull(message = "Transfer date is required")
    @Column(name = "transfer_date", nullable = false)
    private LocalDate transferDate;

    @NotNull(message = "Source warehouse is required")
    @Column(name = "source_warehouse_id", nullable = false)
    private Long sourceWarehouseId;

    @NotNull(message = "Destination warehouse is required")
    @Column(name = "destination_warehouse_id", nullable = false)
    private Long destinationWarehouseId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    @Builder.Default
    private StockTransferStatus status = StockTransferStatus.DRAFT;

    @Column(name = "dispatched_at")
    private Instant dispatchedAt;

    @Column(name = "dispatched_by", length = 100)
    private String dispatchedBy;

    @Column(name = "received_at")
    private Instant receivedAt;

    @Column(name = "received_by", length = 100)
    private String receivedBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by", length = 100)
    private String cancelledBy;

    @Column(name = "cancellation_reason")
    private String cancellationReason;

    @Column(name = "vehicle_number", length = 64)
    private String vehicleNumber;

    @Column(name = "driver_name", length = 100)
    private String driverName;

    @Column(name = "driver_phone", length = 32)
    private String driverPhone;

    @Column(name = "notes")
    private String notes;

    @SuppressWarnings("serial")
    @OneToMany(mappedBy = "stockTransfer", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<StockTransferLine> lines = new ArrayList<>();

    public void addLine(StockTransferLine line) {
        line.setStockTransfer(this);
        line.assignScope(getTenantId(), getCompanyId());
        lines.add(line);
    }

    public void dispatch(String actor) {
        if (this.status != StockTransferStatus.DRAFT) {
            throw new IllegalStateException("Only DRAFT transfers can be dispatched; current status is " + this.status);
        }
        if (lines.isEmpty()) {
            throw new IllegalStateException("Cannot dispatch an empty transfer without lines");
        }
        this.status = StockTransferStatus.DISPATCHED;
        this.dispatchedAt = Instant.now();
        this.dispatchedBy = actor;
    }

    public void receive(String actor) {
        if (this.status != StockTransferStatus.DISPATCHED) {
            throw new IllegalStateException("Only DISPATCHED transfers can be received; current status is " + this.status);
        }
        this.status = StockTransferStatus.RECEIVED;
        this.receivedAt = Instant.now();
        this.receivedBy = actor;
    }

    public void assignFiscalYear(Long fiscalYearId) {
        if (fiscalYearId != null) {
            this.fiscalYearId = fiscalYearId;
        }
    }

    public void cancel(String actor, String reason) {
        if (this.status == StockTransferStatus.RECEIVED) {
            throw new IllegalStateException("Cannot cancel a transfer that has already been RECEIVED at destination");
        }
        this.status = StockTransferStatus.CANCELLED;
        this.cancelledAt = Instant.now();
        this.cancelledBy = actor;
        this.cancellationReason = reason;
    }

    public static StockTransfer createDraft(String transferNumber, LocalDate transferDate,
                                            Long sourceWarehouseId, Long destinationWarehouseId,
                                            String vehicleNumber, String driverName, String driverPhone,
                                            String notes) {
        if (sourceWarehouseId != null && sourceWarehouseId.equals(destinationWarehouseId)) {
            throw new IllegalArgumentException("Source and destination warehouse cannot be the same");
        }
        return StockTransfer.builder()
                .transferNumber(transferNumber)
                .transferDate(transferDate != null ? transferDate : LocalDate.now())
                .sourceWarehouseId(sourceWarehouseId)
                .destinationWarehouseId(destinationWarehouseId)
                .vehicleNumber(vehicleNumber)
                .driverName(driverName)
                .driverPhone(driverPhone)
                .notes(notes)
                .status(StockTransferStatus.DRAFT)
                .build();
    }
}

