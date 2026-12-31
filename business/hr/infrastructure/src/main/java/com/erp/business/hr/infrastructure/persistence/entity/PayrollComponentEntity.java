package com.erp.business.hr.infrastructure.persistence.entity;

import com.erp.business.hr.domain.payroll.CalculationType;
import com.erp.business.hr.domain.payroll.ComponentType;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "payroll_components")
@Getter
@Setter
public class PayrollComponentEntity extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;

    @Column(name = "code", nullable = false, length = 40)
    private String code;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "component_type", nullable = false, length = 20)
    private ComponentType componentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "calculation_type", nullable = false, length = 30)
    private CalculationType calculationType;

    @Column(name = "default_value", nullable = false, precision = 19, scale = 4)
    private BigDecimal defaultValue = BigDecimal.ZERO;

    @Column(name = "is_taxable", nullable = false)
    private boolean taxable = true;

    @Column(name = "is_ssf_base", nullable = false)
    private boolean ssfBase = false;

    @Column(name = "show_on_payslip", nullable = false)
    private boolean showOnPayslip = true;

    @Column(name = "gl_account_id")
    private Long glAccountId;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;
}
