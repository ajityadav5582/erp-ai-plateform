package com.erp.business.inventory.domain;

import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Bill of Materials (BOM) / kitchen recipe defining raw-material consumption for one manufactured item.
 */
@Entity
@Table(
        name = "recipes",
        indexes = {
                @Index(name = "idx_recipes_tenant_company", columnList = "tenant_id, company_id")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true, exclude = {"finishedItem", "yieldUom", "lines"})
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class Recipe extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;
    private static final int QTY_SCALE = 6;

    @NotNull(message = "Finished item is required")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "finished_item_id", nullable = false)
    private Item finishedItem;

    @NotBlank(message = "Recipe code is required")
    @Size(max = 50, message = "Recipe code must not exceed 50 characters")
    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @NotBlank(message = "Recipe name is required")
    @Size(max = 255, message = "Recipe name must not exceed 255 characters")
    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @NotNull(message = "Yield quantity is required")
    @Column(name = "yield_qty", nullable = false, precision = 19, scale = 6)
    @Builder.Default
    private BigDecimal yieldQty = BigDecimal.ONE.setScale(QTY_SCALE, RoundingMode.HALF_UP);

    @NotNull(message = "Yield UOM is required")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "yield_uom_id", nullable = false)
    private Unit yieldUom;

    @NotNull
    @Column(name = "version_no", nullable = false)
    @Builder.Default
    private Integer versionNo = 1;

    @NotNull
    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @OneToMany(mappedBy = "recipe", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC, lineNumber ASC")
    @Builder.Default
    @SuppressWarnings("serial")
    private List<RecipeLine> lines = new ArrayList<>();

    public static Recipe create(Long tenantId,
                                Long companyId,
                                Item finishedItem,
                                String code,
                                String name,
                                BigDecimal yieldQty,
                                Unit yieldUom,
                                Integer versionNo,
                                String notes) {
        if (finishedItem == null) {
            throw new IllegalArgumentException("Finished item is required");
        }
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Recipe code is required");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Recipe name is required");
        }
        BigDecimal effectiveYield = yieldQty != null ? yieldQty : BigDecimal.ONE;
        if (effectiveYield.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Yield quantity must be greater than zero");
        }
        if (yieldUom == null) {
            throw new IllegalArgumentException("Yield UOM is required");
        }

        Recipe recipe = Recipe.builder()
                .finishedItem(finishedItem)
                .code(code.trim().toUpperCase())
                .name(name.trim())
                .yieldQty(effectiveYield.setScale(QTY_SCALE, RoundingMode.HALF_UP))
                .yieldUom(yieldUom)
                .versionNo(versionNo != null && versionNo > 0 ? versionNo : 1)
                .isActive(true)
                .notes(notes != null && !notes.isBlank() ? notes.trim() : null)
                .build();
        recipe.assignScope(tenantId, companyId);
        return recipe;
    }

    public void addLine(RecipeLine line) {
        if (line == null) {
            return;
        }
        if (this.getTenantId() != null && this.getCompanyId() != null) {
            line.assignScope(this.getTenantId(), this.getCompanyId());
        }
        line.setRecipe(this);
        this.lines.add(line);
    }

    public void clearLines() {
        for (RecipeLine line : this.lines) {
            line.setRecipe(null);
        }
        this.lines.clear();
    }

    public void updateDetails(String code, String name, BigDecimal yieldQty, Unit yieldUom, String notes) {
        if (code != null && !code.isBlank()) {
            this.code = code.trim().toUpperCase();
        }
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
        }
        if (yieldQty != null) {
            if (yieldQty.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Yield quantity must be greater than zero");
            }
            this.yieldQty = yieldQty.setScale(QTY_SCALE, RoundingMode.HALF_UP);
        }
        if (yieldUom != null) {
            this.yieldUom = yieldUom;
        }
        this.notes = notes != null && !notes.isBlank() ? notes.trim() : null;
    }

    public void activate() {
        this.isActive = true;
    }

    public void deactivate() {
        this.isActive = false;
    }
}
