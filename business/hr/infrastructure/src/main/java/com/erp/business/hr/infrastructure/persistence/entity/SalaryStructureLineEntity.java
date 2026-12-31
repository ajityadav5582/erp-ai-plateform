package com.erp.business.hr.infrastructure.persistence.entity;

import com.erp.business.hr.domain.payroll.CalculationType;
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
@Table(name = "salary_structure_lines")
@Getter
@Setter
public class SalaryStructureLineEntity extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;

    @Column(name = "salary_structure_id", nullable = false)
    private Long salaryStructureId;

    @Column(name = "component_id", nullable = false)
    private Long componentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "override_calculation_type", length = 30)
    private CalculationType overrideCalculationType;

    @Column(name = "override_value", precision = 19, scale = 4)
    private BigDecimal overrideValue;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;
}
