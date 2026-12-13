package com.erp.business.pos.analytics;

import com.erp.business.pos.analytics.dto.PosBreakdownDto.PosBreakdownsResponse;

import java.time.LocalDate;

public interface PosBreakdownService {

    PosBreakdownsResponse getBreakdowns(
            Long tenantId,
            Long companyId,
            LocalDate from,
            LocalDate to,
            Long branchId,
            boolean companyWide,
            String currency,
            int limit
    );
}
