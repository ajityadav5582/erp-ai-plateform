package com.erp.business.inventory.domain;

import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/**
 * Single ingredient line within a {@link Recipe}.
 */
@Entity
@Table(
        name = "recipe_lines",
        indexes = {
                @Index(name = "idx_recipe_lines_tenant_company_recipe", columnList = "tenant_id, company_id, recipe_id")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true, exclude = {"recipe", "ingredientItem", "uom"})
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class RecipeLine extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;
    private static final int QTY_SCALE = 6;
    private static final int PCT_SCALE = 4;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipe_id", nullable = false)
    private Recipe recipe;

    @NotNull(message = "Line number is required")
    @Column(name = "line_number", nullable = false)
    private Integer lineNumber;

    @NotNull(message = "Ingredient item is required")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ingredient_item_id", nullable = false)
    private Item ingredientItem;

    @NotNull(message = "Net quantity is required")
    @Column(name = "net_qty", nullable = false, precision = 19, scale = 6)
    private BigDecimal netQty;

    @NotNull(message = "Ingredient UOM is required")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uom_id", nullable = false)
    private Unit uom;

    @NotNull
    @Column(name = "wastage_pct", nullable = false, precision = 7, scale = 4)
    @Builder.Default
    private BigDecimal wastagePct = BigDecimal.ZERO.setScale(PCT_SCALE, RoundingMode.HALF_UP);

    @NotNull
    @Column(name = "sort_order", nullable = false)
    @Builder.Default
    private Integer sortOrder = 0;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    public static RecipeLine create(Long tenantId,
                                    Long companyId,
                                    Integer lineNumber,
                                    Item ingredientItem,
                                    BigDecimal netQty,
                                    Unit uom,
                                    BigDecimal wastagePct,
                                    Integer sortOrder,
                                    String notes) {
        if (ingredientItem == null) {
            throw new IllegalArgumentException("Ingredient item is required");
        }
        if (netQty == null || netQty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Ingredient quantity must be greater than zero");
        }
        if (uom == null) {
            throw new IllegalArgumentException("Ingredient UOM is required");
        }
        BigDecimal effectiveWastage = wastagePct != null ? wastagePct : BigDecimal.ZERO;
        if (effectiveWastage.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Wastage percentage cannot be negative");
        }

        RecipeLine line = RecipeLine.builder()
                .lineNumber(lineNumber != null && lineNumber > 0 ? lineNumber : 1)
                .ingredientItem(ingredientItem)
                .netQty(netQty.setScale(QTY_SCALE, RoundingMode.HALF_UP))
                .uom(uom)
                .wastagePct(effectiveWastage.setScale(PCT_SCALE, RoundingMode.HALF_UP))
                .sortOrder(sortOrder != null ? sortOrder : 0)
                .notes(notes != null && !notes.isBlank() ? notes.trim() : null)
                .build();
        line.assignScope(tenantId, companyId);
        return line;
    }
}
