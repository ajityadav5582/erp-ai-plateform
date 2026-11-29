package com.erp.business.finance.domain;

import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.util.ArrayList;
import java.util.List;

/**
 * Account Group representing the tree structure of the Chart of Accounts (COA).
 * e.g., 1000 - Assets -> 1100 - Current Assets -> 1110 - Cash and Cash Equivalents.
 */
@Entity
@Table(
        name = "account_groups",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_account_groups_code",
                        columnNames = {"tenant_id", "company_id", "code"}
                )
        },
        indexes = {
                @Index(name = "idx_account_groups_scope", columnList = "tenant_id, company_id"),
                @Index(name = "idx_account_groups_parent", columnList = "tenant_id, company_id, parent_id"),
                @Index(name = "idx_account_groups_root", columnList = "tenant_id, company_id, root_type")
        }
)
@Getter
@Setter(AccessLevel.PACKAGE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true, exclude = {"parent", "subgroups", "accounts"})
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
@SuppressWarnings("serial")
public class AccountGroup extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "Account group code is required")
    @Column(name = "code", nullable = false, length = 32)
    private String code;

    @NotBlank(message = "Account group name is required")
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "name_nepali", length = 150)
    private String nameNepali;

    @NotNull(message = "Root type is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "root_type", nullable = false, length = 20)
    private AccountRootType rootType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private AccountGroup parent;

    @Builder.Default
    @OneToMany(mappedBy = "parent", cascade = CascadeType.ALL)
    private List<AccountGroup> subgroups = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "accountGroup")
    private List<Account> accounts = new ArrayList<>();

    @Builder.Default
    @Column(name = "display_order", nullable = false)
    private Integer displayOrder = 0;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    public static AccountGroup create(Long tenantId, Long companyId, String code,
                                      String name, String nameNepali, AccountRootType rootType,
                                      AccountGroup parent, Integer displayOrder) {
        AccountGroup group = AccountGroup.builder()
                .code(code != null ? code.trim().toUpperCase() : null)
                .name(name != null ? name.trim() : null)
                .nameNepali(nameNepali != null ? nameNepali.trim() : null)
                .rootType(rootType)
                .parent(parent)
                .displayOrder(displayOrder != null ? displayOrder : 0)
                .isActive(true)
                .build();
        group.assignScope(tenantId, companyId);
        return group;
    }

    public void updateDetails(String name, String nameNepali, Integer displayOrder, Boolean isActive) {
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
        }
        if (nameNepali != null) {
            this.nameNepali = nameNepali.trim();
        }
        if (displayOrder != null) {
            this.displayOrder = displayOrder;
        }
        if (isActive != null) {
            this.isActive = isActive;
        }
    }
}

