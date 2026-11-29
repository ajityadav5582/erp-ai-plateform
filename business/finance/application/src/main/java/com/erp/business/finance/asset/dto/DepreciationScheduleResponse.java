package com.erp.business.finance.asset.dto;

import com.erp.business.finance.domain.DepreciationPool;

import java.math.BigDecimal;

/**
 * Schedule 2 WDV calculation row for one pool (Block A, B, C, D, or E).
 */
public record DepreciationScheduleResponse(
        DepreciationPool pool,
        String poolDescription,
        BigDecimal depreciationRate,
        BigDecimal openingWdv,
        BigDecimal additionsDuringYear,
        BigDecimal admissibleAdditions,
        BigDecimal unabsorbedAdditions,
        BigDecimal disposalsDuringYear,
        BigDecimal depreciationBase,
        BigDecimal depreciationAmount,
        BigDecimal closingWdv,
        int assetCount
) {}

