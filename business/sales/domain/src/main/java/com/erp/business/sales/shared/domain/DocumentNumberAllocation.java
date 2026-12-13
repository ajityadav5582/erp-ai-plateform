package com.erp.business.sales.shared.domain;

import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Audit record of a single document-number allocation.
 */
@Entity
@Table(
        name = "document_number_allocations",
        indexes = @Index(name = "idx_document_number_allocations_scope",
                columnList = "tenant_id, company_id, document_type, period_key")
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class DocumentNumberAllocation extends TenantScopedEntity<Long> implements BranchScoped {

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

    @Column(name = "period_key", nullable = false, length = 40)
    private String periodKey;

    @Column(name = "allocated_value", nullable = false)
    private Long allocatedValue;

    @Column(name = "formatted_number", nullable = false, length = 80)
    private String formattedNumber;

    @Column(name = "allocated_at", nullable = false)
    @Builder.Default
    private Instant allocatedAt = Instant.now();

    @Column(name = "allocated_by", length = 100)
    private String allocatedBy;

    @Column(name = "document_id")
    private Long documentId;

    @Column(name = "idempotency_key", length = 100)
    private String idempotencyKey;
}
