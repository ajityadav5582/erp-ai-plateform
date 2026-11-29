package com.erp.business.inventory.domain;

import com.erp.business.inventory.shared.domain.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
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
 * Brand / Manufacturer master representing product branding (e.g. Asian Paints, Wai Wai, Goldstar).
 */
@Entity
@Table(
        name = "brands",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_company_brand_name",
                        columnNames = {"company_id", "name"}
                )
        },
        indexes = {
                @Index(name = "idx_brands_tenant_company", columnList = "tenant_id, company_id")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class Brand extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "Brand name is required")
    @Size(max = 100, message = "Brand name must not exceed 100 characters")
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Size(max = 50, message = "Brand code must not exceed 50 characters")
    @Column(name = "code", length = 50)
    private String code;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @NotNull(message = "Active status is required")
    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    public static Brand create(Long tenantId, Long companyId, String name, String code, String description) {
        Brand brand = new Brand();
        brand.setTenantId(tenantId);
        brand.setCompanyId(companyId);
        brand.setName(name != null ? name.trim() : null);
        brand.setCode(code != null && !code.isBlank() ? code.trim().toUpperCase() : null);
        brand.setDescription(description != null && !description.isBlank() ? description.trim() : null);
        brand.setIsActive(true);
        return brand;
    }

    public void update(String name, String code, String description, Boolean isActive) {
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
        }
        if (code != null) {
            this.code = code.trim().isEmpty() ? null : code.trim().toUpperCase();
        }
        if (description != null) {
            this.description = description.trim().isEmpty() ? null : description.trim();
        }
        if (isActive != null) {
            this.isActive = isActive;
        }
    }
}

