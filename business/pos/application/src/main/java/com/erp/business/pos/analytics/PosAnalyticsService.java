package com.erp.business.pos.analytics;

import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PosAnalyticsGranularity;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PosExceptionsResponse;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PosTrendAnalyticsResponse;

import java.time.LocalDate;

public interface PosAnalyticsService {

    PosTrendAnalyticsResponse getTrendAnalytics(
            Long tenantId,
            Long companyId,
            LocalDate from,
            LocalDate to,
            PosAnalyticsGranularity granularity,
            Long branchId,
            boolean companyWide,
            String currency
    );

    PosExceptionsResponse getExceptions(
            Long tenantId,
            Long companyId,
            Long branchId,
            boolean companyWide,
            int limit
    );
}
