package com.erp.business.pos.restaurant.domain;

import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * A physical table in a restaurant. Restaurant-only entity; retail companies
 * never use these. Status drives the table grid UI.
 */
@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(
        name = "pos_tables",
        indexes = {
                @Index(name = "idx_pos_tables_tenant_company", columnList = "tenant_id, company_id"),
                @Index(name = "idx_pos_tables_tenant_company_branch", columnList = "tenant_id, company_id, branch_id")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class PosTable extends TenantScopedEntity<Long> implements BranchScoped {

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_REQUIRED;
    }


    private static final long serialVersionUID = 1L;

    public enum Status { FREE, OCCUPIED, ORDERED, RESERVED, BILLING, CLEANING }

    @Size(max = 20)
    @Column(name = "table_number", nullable = false, length = 20)
    private String tableNumber;

    @Column(name = "capacity", nullable = false)
    @Builder.Default
    private int capacity = 4;

    @Size(max = 50)
    @Column(name = "section", length = 50)
    private String section;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private Status status = Status.FREE;

    @Column(name = "current_session_id")
    private Long currentSessionId;

    @Column(name = "branch_id")
    private Long branchId;

    public void occupy(Long sessionId) {
        this.status = Status.OCCUPIED;
        this.currentSessionId = sessionId;
    }

    public void free() {
        this.status = Status.FREE;
        this.currentSessionId = null;
    }

    public void markOrdered() {
        this.status = Status.ORDERED;
    }

    public void markCleaning() {
        this.status = Status.CLEANING;
    }

    public void markBilling() {
        this.status = Status.BILLING;
    }

    public void update(String tableNumber, Integer capacity, String section) {
        update(tableNumber, capacity, section, this.branchId);
    }

    public void update(String tableNumber, Integer capacity, String section, Long branchId) {
        if (tableNumber != null && !tableNumber.isBlank()) {
            this.tableNumber = tableNumber.trim();
        }
        if (capacity != null && capacity > 0) {
            this.capacity = capacity;
        }
        if (section != null) {
            this.section = section.trim();
        }
        if (branchId != null) {
            this.branchId = branchId;
        }
    }

    public void setBranchId(Long branchId) {
        this.branchId = branchId;
    }

    public void setStatus(Status status) {
        this.status = status;
    }
}
