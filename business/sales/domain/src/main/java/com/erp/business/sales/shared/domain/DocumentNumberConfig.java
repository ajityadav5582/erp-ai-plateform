package com.erp.business.sales.shared.domain;

import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Per-scope configuration of a document-number series (prefix, width, separator,
 * reset policy, starting value). When no row exists for a scope the numbering
 * service falls back to its built-in defaults.
 */
@Entity
@Table(
        name = "document_number_configs",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_document_number_configs_scope",
                columnNames = {"tenant_id", "company_id", "branch_id", "document_type"}
        ),
        indexes = @Index(name = "idx_document_number_configs_scope",
                columnList = "tenant_id, company_id, document_type")
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class DocumentNumberConfig extends TenantScopedEntity<Long> implements BranchScoped {

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_OPTIONAL;
    }


    private static final long serialVersionUID = 1L;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "document_type", nullable = false, length = 40)
    private String documentType;

    @Column(name = "prefix", nullable = false, length = 20)
    private String prefix;

    @Column(name = "suffix", length = 20)
    private String suffix;

    @Column(name = "width", nullable = false)
    @Builder.Default
    private Integer width = 6;

    @Column(name = "separator", nullable = false, length = 5)
    @Builder.Default
    private String separator = "-";

    @Column(name = "reset_policy", nullable = false, length = 20)
    @Builder.Default
    private String resetPolicy = "YEARLY";

    @Column(name = "start_value", nullable = false)
    @Builder.Default
    private Long startValue = 0L;

    @Column(name = "current_value", nullable = false)
    @Builder.Default
    private Long currentValue = 0L;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = Boolean.TRUE;
}
