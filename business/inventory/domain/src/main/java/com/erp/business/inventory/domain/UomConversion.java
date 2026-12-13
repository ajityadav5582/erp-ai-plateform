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
import lombok.ToString;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Defines a multiplicative conversion factor from {@link #fromUnit} to {@link #toUnit},
 * scoped to a tenant and company and optionally overridden for a specific {@link Item}.
 */
@Entity
@Table(
        name = "uom_conversions",
        indexes = {
                @Index(name = "idx_uom_conversions_tenant_company", columnList = "tenant_id, company_id")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true, exclude = {"fromUnit", "toUnit", "item"})
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class UomConversion extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;
    private static final int FACTOR_SCALE = 8;

    @NotNull(message = "Source unit is required")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_unit_id", nullable = false)
    private Unit fromUnit;

    @NotNull(message = "Target unit is required")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "to_unit_id", nullable = false)
    private Unit toUnit;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id")
    private Item item;

    @NotNull(message = "Conversion factor is required")
    @Column(name = "conversion_factor", nullable = false, precision = 19, scale = 8)
    private BigDecimal conversionFactor;

    @NotNull
    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    public static UomConversion create(Long tenantId,
                                       Long companyId,
                                       Unit fromUnit,
                                       Unit toUnit,
                                       Item item,
                                       BigDecimal conversionFactor) {
        if (fromUnit == null || toUnit == null) {
            throw new IllegalArgumentException("Both source and target units are required");
        }
        if (fromUnit.getId() != null && fromUnit.getId().equals(toUnit.getId())) {
            throw new IllegalArgumentException("Source and target units must be different");
        }
        if (conversionFactor == null || conversionFactor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Conversion factor must be greater than zero");
        }
        UomConversion conversion = UomConversion.builder()
                .fromUnit(fromUnit)
                .toUnit(toUnit)
                .item(item)
                .conversionFactor(conversionFactor.setScale(FACTOR_SCALE, RoundingMode.HALF_UP))
                .isActive(true)
                .build();
        conversion.assignScope(tenantId, companyId);
        return conversion;
    }

    public void updateFactor(BigDecimal factor) {
        if (factor == null || factor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Conversion factor must be greater than zero");
        }
        this.conversionFactor = factor.setScale(FACTOR_SCALE, RoundingMode.HALF_UP);
        this.isActive = true;
    }

    public void deactivate() {
        this.isActive = false;
    }

    public void activate() {
        this.isActive = true;
    }
}
