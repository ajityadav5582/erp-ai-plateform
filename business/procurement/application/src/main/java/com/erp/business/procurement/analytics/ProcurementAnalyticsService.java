package com.erp.business.procurement.analytics;

import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.ProcurementExceptionsResponse;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.ProcurementTrendAnalyticsResponse;

import java.time.LocalDate;

public interface ProcurementAnalyticsService {

    ProcurementTrendAnalyticsResponse getTrendAnalytics(
            Long tenantId,
            Long companyId,
            LocalDate from,
            LocalDate to,
            AnalyticsGranularity granularity,
            Long requestedBranchId,
            boolean companyWide,
            String currency
    );

    ProcurementExceptionsResponse getExceptions(
            Long tenantId,
            Long companyId,
            Long requestedBranchId,
            boolean companyWide,
            int limit
    );
}
