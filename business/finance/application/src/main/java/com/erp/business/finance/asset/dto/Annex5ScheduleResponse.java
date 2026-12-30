package com.erp.business.finance.asset.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record Annex5ScheduleResponse(
        String companyName,
        String companyPan,
        Long fiscalYearId,
        String fiscalYearCode,
        LocalDate fromDate,
        LocalDate toDate,
        List<Annex5PoolRowResponse> pools,
        BigDecimal totalOpeningWdv,
        BigDecimal totalAdditionsGross,
        BigDecimal totalAbsorbedAdditions,
        BigDecimal totalUnabsorbedAdditions,
        BigDecimal totalDisposals,
        BigDecimal totalDepreciationBase,
        BigDecimal totalEligibleDepreciation,
        BigDecimal totalClosingWdv
) {}
