package com.erp.business.hr.infrastructure.persistence.entity;

import com.erp.platform.data.lock.OptimisticLock;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Supports system-default tax slabs (tenant_id IS NULL, company_id IS NULL) as well
 * as company-specific overrides, so it extends OptimisticLock directly rather than
 * TenantScopedEntity.
 */
@Entity
@Table(name = "payroll_tax_slabs")
@Getter
@Setter
public class PayrollTaxSlabEntity extends OptimisticLock<Long> {

    private static final long serialVersionUID = 1L;

    @Column(name = "tenant_id")
    private Long tenantId;

    @Column(name = "company_id")
    private Long companyId;

    @Column(name = "fiscal_year_id")
    private Long fiscalYearId;

    @Column(name = "fiscal_year_label", nullable = false, length = 20)
    private String fiscalYearLabel;

    @Column(name = "marital_status", nullable = false, length = 16)
    private String maritalStatus = "ALL";

    @Column(name = "min_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal minAmount;

    @Column(name = "max_amount", precision = 19, scale = 4)
    private BigDecimal maxAmount;

    @Column(name = "tax_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal taxRate;

    @Column(name = "is_sst_band", nullable = false)
    private boolean sstBand = false;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
