package com.erp.business.hr.domain.payroll;

import java.math.BigDecimal;

public record PayrollComputedLine(
        String componentCode,
        String componentName,
        ComponentType componentType,
        BigDecimal amount
) {
}
