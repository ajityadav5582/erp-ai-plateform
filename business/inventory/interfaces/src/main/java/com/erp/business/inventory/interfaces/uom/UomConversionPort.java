package com.erp.business.inventory.interfaces.uom;

import java.math.BigDecimal;
import java.util.List;

/**
 * Public cross-module contract for Unit of Measure conversions.
 */
public interface UomConversionPort {

    /**
     * Converts {@code qty} from {@code fromUnitId} to {@code toUnitId}, rounding to the target
     * unit's configured {@code decimalScale}.
     */
    BigDecimal convert(Long tenantId, Long companyId, Long itemId, Long fromUnitId, Long toUnitId, BigDecimal qty);

    /**
     * Converts {@code qty} from {@code fromUnitId} to {@code toUnitId}. When
     * {@code forRecipeExplosion} is {@code true}, preserves scale 6 precision instead of integer
     * truncation on discrete base units.
     */
    BigDecimal convert(Long tenantId, Long companyId, Long itemId, Long fromUnitId, Long toUnitId,
                       BigDecimal qty, boolean forRecipeExplosion);

    List<UomConversionDto> listConversions(Long tenantId, Long companyId);

    UomConversionDto saveConversion(Long tenantId, Long companyId,
                                    Long fromUnitId, Long toUnitId,
                                    Long itemId, BigDecimal conversionFactor);

    void deactivateConversion(Long tenantId, Long companyId, Long conversionId);
}
