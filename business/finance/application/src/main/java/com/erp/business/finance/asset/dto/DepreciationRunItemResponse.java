package com.erp.business.finance.asset.dto;

import com.erp.business.finance.domain.DepreciationRunStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DepreciationRunItemResponse(
        Long id,
        Long fiscalYearId,
        String fiscalYearCode,
        Long assetId,
        String assetCode,
        String assetName,
        LocalDate periodEndDate,
        BigDecimal depreciationAmount,
        BigDecimal openingWdv,
        BigDecimal closingWdv,
        Long voucherId,
        String voucherNumber,
        Long reversalVoucherId,
        DepreciationRunStatus status
) {}
