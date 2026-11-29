package com.erp.business.finance.asset.dto;

import java.math.BigDecimal;
import java.util.List;

public record DepreciationRunResponse(
        String fiscalYearCode,
        BigDecimal totalDepreciation,
        String voucherNumber,
        Long voucherId,
        List<DepreciationScheduleResponse> poolSchedules
) {}

