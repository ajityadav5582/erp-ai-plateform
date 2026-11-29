package com.erp.business.inventory.domain;

import com.erp.business.inventory.shared.domain.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Secondary / alternate barcodes for an item (e.g. Master carton barcode, manufacturer alias, inner pack).
 */
@Entity
@Table(
        name = "item_barcodes",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_company_item_barcode_entry",
                        columnNames = {"company_id", "barcode"}
                )
        },
        indexes = {
                @Index(name = "idx_item_barcodes_item", columnList = "item_id"),
                @Index(name = "idx_item_barcodes_lookup", columnList = "tenant_id, company_id, barcode")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class ItemBarcode extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "Item is required")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id", nullable = false)
    @ToString.Exclude
    private Item item;

    @NotBlank(message = "Barcode is required")
    @Size(max = 100, message = "Barcode must not exceed 100 characters")
    @Column(name = "barcode", nullable = false, length = 100)
    private String barcode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "packaging_uom_id")
    @ToString.Exclude
    private Unit packagingUom;

    @Size(max = 100, message = "Description must not exceed 100 characters")
    @Column(name = "description", length = 100)
    private String description;

    @Column(name = "is_primary", nullable = false)
    @Builder.Default
    private Boolean isPrimary = false;

    public static ItemBarcode create(Long tenantId, Long companyId, Item item, String barcode, Unit packagingUom, String description, Boolean isPrimary) {
        ItemBarcode b = new ItemBarcode();
        b.setTenantId(tenantId);
        b.setCompanyId(companyId);
        b.setItem(item);
        b.setBarcode(barcode != null ? barcode.trim() : null);
        b.setPackagingUom(packagingUom);
        b.setDescription(description != null && !description.isBlank() ? description.trim() : null);
        b.setIsPrimary(Boolean.TRUE.equals(isPrimary));
        return b;
    }
}

