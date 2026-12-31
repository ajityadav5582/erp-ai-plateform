package com.erp.platform.hr.domain.tax;

import java.math.BigDecimal;

public enum RemoteAreaCategory {
    NONE(BigDecimal.ZERO),
    A(new BigDecimal("50000.0000")),
    B(new BigDecimal("40000.0000")),
    C(new BigDecimal("30000.0000")),
    D(new BigDecimal("20000.0000")),
    E(new BigDecimal("10000.0000"));

    private final BigDecimal annualExemption;

    RemoteAreaCategory(BigDecimal annualExemption) {
        this.annualExemption = annualExemption;
    }

    public BigDecimal annualExemption() {
        return annualExemption;
    }
}
