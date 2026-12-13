package com.erp.business.pos.interfaces.integration;

import java.math.BigDecimal;

/**
 * Immutable snapshot of a POS transaction line needed by downstream Sales invoice creation.
 */
public record PosSaleLineSnapshot(
        Long itemId,
        String uomCode,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal discountPercentage,
        String vatType,
        BigDecimal vatRate,
        String description
) {
}
