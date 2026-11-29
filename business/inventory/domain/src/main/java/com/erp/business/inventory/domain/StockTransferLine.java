package com.erp.business.inventory.domain;

import com.erp.business.inventory.shared.domain.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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

@Entity
@Table(
        name = "stock_transfer_lines",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_stock_transfer_lines_line",
                columnNames = {"tenant_id", "company_id", "stock_transfer_id", "line_number"}
        )
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true, exclude = "stockTransfer")
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class StockTransferLine extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;
    private static final int QTY_SCALE = 6;
    private static final int MONEY_SCALE = 4;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_transfer_id", nullable = false)
    private StockTransfer stockTransfer;

    @NotNull
    @Column(name = "line_number", nullable = false)
    private Integer lineNumber;

    @NotNull
    @Column(name = "item_id", nullable = false)
    private Long itemId;

    @Column(name = "uom_id")
    private Long uomId;

    @Column(name = "uom_code", nullable = false, length = 32)
    private String uomCode;

    @NotNull
    @Column(name = "requested_quantity", nullable = false, precision = 19, scale = QTY_SCALE)
    private BigDecimal requestedQuantity;

    @Column(name = "dispatched_quantity", precision = 19, scale = QTY_SCALE)
    private BigDecimal dispatchedQuantity;

    @Column(name = "received_quantity", precision = 19, scale = QTY_SCALE)
    private BigDecimal receivedQuantity;

    @Column(name = "unit_cost", precision = 19, scale = MONEY_SCALE)
    private BigDecimal unitCost;

    @Column(name = "notes")
    private String notes;

    public static StockTransferLine create(Integer lineNumber, Long itemId, Long uomId, String uomCode,
                                           BigDecimal requestedQuantity, BigDecimal unitCost, String notes) {
        return StockTransferLine.builder()
                .lineNumber(lineNumber)
                .itemId(itemId)
                .uomId(uomId)
                .uomCode(uomCode != null ? uomCode : "PCS")
                .requestedQuantity(requestedQuantity != null ? requestedQuantity.setScale(QTY_SCALE, RoundingMode.HALF_UP) : BigDecimal.ZERO)
                .dispatchedQuantity(requestedQuantity != null ? requestedQuantity.setScale(QTY_SCALE, RoundingMode.HALF_UP) : BigDecimal.ZERO)
                .receivedQuantity(requestedQuantity != null ? requestedQuantity.setScale(QTY_SCALE, RoundingMode.HALF_UP) : BigDecimal.ZERO)
                .unitCost(unitCost != null ? unitCost.setScale(MONEY_SCALE, RoundingMode.HALF_UP) : BigDecimal.ZERO)
                .notes(notes)
                .build();
    }
}

