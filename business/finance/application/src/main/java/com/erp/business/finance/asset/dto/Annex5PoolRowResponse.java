package com.erp.business.finance.asset.dto;

import com.erp.business.finance.domain.DepreciationPool;

import java.math.BigDecimal;

public record Annex5PoolRowResponse(
        DepreciationPool pool,
        String poolDescription,
        BigDecimal ratePercent,
        BigDecimal openingWdv,
        BigDecimal additionsGross,
        BigDecimal additionsFullTerm,
        BigDecimal additionsTwoThirds,
        BigDecimal additionsOneThird,
        BigDecimal absorbedAdditions,
        BigDecimal unabsorbedAdditions,
        BigDecimal disposals,
        BigDecimal depreciationBase,
        BigDecimal eligibleDepreciation,
        BigDecimal closingWdv,
        int assetCount
) {}
