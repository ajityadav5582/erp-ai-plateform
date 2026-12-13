package com.erp.business.inventory.interfaces.uom;

import java.math.BigDecimal;

/**
 * Immutable DTO describing a UOM conversion rule scoped to a company (and optional item override).
 */
public record UomConversionDto(
        Long id,
        Long tenantId,
        Long companyId,
        Long fromUnitId,
        String fromUnitCode,
        String fromUnitName,
        Long toUnitId,
        String toUnitCode,
        String toUnitName,
        Long itemId,
        BigDecimal conversionFactor,
        Boolean isActive
) {
}
