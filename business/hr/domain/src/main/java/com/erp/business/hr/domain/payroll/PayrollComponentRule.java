package com.erp.business.hr.domain.payroll;

import java.math.BigDecimal;

public record PayrollComponentRule(
        String code,
        String name,
        ComponentType componentType,
        CalculationType calculationType,
        BigDecimal value,
        boolean isTaxable,
        boolean isSsfBase
) {
}
