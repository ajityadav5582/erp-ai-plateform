package com.erp.platform.hr.domain.tax;

import java.math.BigDecimal;

public record TaxSlabRule(
        BigDecimal minAmount,
        BigDecimal maxAmount,
        BigDecimal taxRate,
        boolean isSstBand,
        int sortOrder
) {
}
