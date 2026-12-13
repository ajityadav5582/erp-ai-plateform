package com.erp.business.finance.domain;

import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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

import java.math.BigDecimal;

/**
 * Leaf Account Head (खाता शीर्ष) in the General Ledger.
 * e.g., "1010 - Cash in Hand", "1020 - Nabil Bank", "2010 - VAT Output 13%".
 */
@Entity
@Table(
        name = "accounts",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_accounts_code",
                        columnNames = {"tenant_id", "company_id", "code"}
                )
        },
        indexes = {
                @Index(name = "idx_accounts_scope", columnList = "tenant_id, company_id"),
                @Index(name = "idx_accounts_group", columnList = "tenant_id, company_id, account_group_id"),
                @Index(name = "idx_accounts_root", columnList = "tenant_id, company_id, root_type"),
                @Index(name = "idx_accounts_bank_cash", columnList = "tenant_id, company_id, is_bank_or_cash"),
                @Index(name = "idx_accounts_branch", columnList = "tenant_id, company_id, branch_id"),
                @Index(name = "idx_accounts_classification", columnList = "tenant_id, company_id, classification")
        }
)
@Getter
@Setter(AccessLevel.PACKAGE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true, exclude = "accountGroup")
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class Account extends TenantScopedEntity<Long> implements BranchScoped {

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_OPTIONAL;
    }


    private static final long serialVersionUID = 1L;

    @Column(name = "branch_id")
    private Long branchId;

    @NotNull(message = "Account group is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_group_id", nullable = false)
    private AccountGroup accountGroup;

    @NotBlank(message = "Account code is required")
    @Column(name = "code", nullable = false, length = 32)
    private String code;

    @NotBlank(message = "Account name is required")
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "name_nepali", length = 200)
    private String nameNepali;

    @NotNull(message = "Root type is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "root_type", nullable = false, length = 20)
    private AccountRootType rootType;

    @Enumerated(EnumType.STRING)
    @Column(name = "classification", length = 50)
    private AccountClassification classification;

    @Builder.Default
    @Column(name = "is_bank_or_cash", nullable = false)
    private Boolean isBankOrCash = false;

    @Builder.Default
    @Column(name = "is_reconciliation", nullable = false)
    private Boolean isReconciliation = false;

    @Builder.Default
    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "NPR";

    @Builder.Default
    @Column(name = "is_system_account", nullable = false)
    private Boolean isSystemAccount = false;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Builder.Default
    @Column(name = "opening_balance", nullable = false, precision = 19, scale = 4)
    private BigDecimal openingBalance = BigDecimal.ZERO;

    public AccountClassification resolveClassification() {
        if (this.classification != null) {
            return this.classification;
        }
        return AccountClassification.infer(this.rootType, this.code, this.isBankOrCash);
    }

    public static Account create(Long tenantId, Long companyId, Long branchId, AccountGroup group,
                                 String code, String name, String nameNepali,
                                 AccountClassification classification,
                                 Boolean isBankOrCash, Boolean isReconciliation,
                                 String currency, Boolean isSystemAccount) {
        AccountClassification resolvedClass = classification != null
                ? classification
                : AccountClassification.infer(group != null ? group.getRootType() : null, code, isBankOrCash);

        Account account = Account.builder()
                .branchId(branchId)
                .accountGroup(group)
                .code(code != null ? code.trim().toUpperCase() : null)
                .name(name != null ? name.trim() : null)
                .nameNepali(nameNepali != null ? nameNepali.trim() : null)
                .rootType(group != null ? group.getRootType() : null)
                .classification(resolvedClass)
                .isBankOrCash(Boolean.TRUE.equals(isBankOrCash))
                .isReconciliation(Boolean.TRUE.equals(isReconciliation))
                .currency(currency != null && !currency.isBlank() ? currency.trim().toUpperCase() : "NPR")
                .isSystemAccount(Boolean.TRUE.equals(isSystemAccount))
                .isActive(true)
                .openingBalance(BigDecimal.ZERO)
                .build();
        account.assignScope(tenantId, companyId);
        return account;
    }

    public static Account create(Long tenantId, Long companyId, Long branchId, AccountGroup group,
                                 String code, String name, String nameNepali,
                                 Boolean isBankOrCash, Boolean isReconciliation,
                                 String currency, Boolean isSystemAccount) {
        return create(tenantId, companyId, branchId, group, code, name, nameNepali, null, isBankOrCash, isReconciliation, currency, isSystemAccount);
    }

    public static Account create(Long tenantId, Long companyId, AccountGroup group,
                                 String code, String name, String nameNepali,
                                 AccountClassification classification,
                                 Boolean isBankOrCash, Boolean isReconciliation,
                                 String currency, Boolean isSystemAccount) {
        return create(tenantId, companyId, null, group, code, name, nameNepali, classification, isBankOrCash, isReconciliation, currency, isSystemAccount);
    }

    public static Account create(Long tenantId, Long companyId, AccountGroup group,
                                 String code, String name, String nameNepali,
                                 Boolean isBankOrCash, Boolean isReconciliation,
                                 String currency, Boolean isSystemAccount) {
        return create(tenantId, companyId, null, group, code, name, nameNepali, null, isBankOrCash, isReconciliation, currency, isSystemAccount);
    }

    public void assignBranch(Long branchId) {
        this.branchId = branchId;
    }

    public void updateOpeningBalance(BigDecimal openingBalance) {
        this.openingBalance = openingBalance != null ? openingBalance : BigDecimal.ZERO;
    }

    public void updateDetails(String name, String nameNepali, AccountClassification classification,
                              Boolean isBankOrCash, Boolean isReconciliation, Boolean isActive) {
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
        }
        if (nameNepali != null) {
            this.nameNepali = nameNepali.trim();
        }
        if (classification != null) {
            this.classification = classification;
        }
        if (isBankOrCash != null) {
            this.isBankOrCash = isBankOrCash;
        }
        if (isReconciliation != null) {
            this.isReconciliation = isReconciliation;
        }
        if (isActive != null) {
            this.isActive = isActive;
        }
    }

    public void updateDetails(String name, String nameNepali, Boolean isBankOrCash,
                              Boolean isReconciliation, Boolean isActive) {
        updateDetails(name, nameNepali, null, isBankOrCash, isReconciliation, isActive);
    }
}

