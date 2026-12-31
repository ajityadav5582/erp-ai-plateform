package com.erp.platform.hr.domain.tax;

import java.math.BigDecimal;
import java.math.RoundingMode;

public enum PayrollRoundingMode {
    NEAREST_RUPEE,
    TWO_DECIMALS;

    public BigDecimal round(BigDecimal amount) {
        if (amount == null) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        if (this == NEAREST_RUPEE) {
            return amount.setScale(0, RoundingMode.HALF_UP).setScale(4, RoundingMode.HALF_UP);
        }
        return amount.setScale(2, RoundingMode.HALF_UP).setScale(4, RoundingMode.HALF_UP);
    }
}
