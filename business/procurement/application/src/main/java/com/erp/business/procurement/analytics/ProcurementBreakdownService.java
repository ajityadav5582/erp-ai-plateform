package com.erp.business.procurement.analytics;

import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.ProcurementBreakdownsResponse;

import java.time.LocalDate;

public interface ProcurementBreakdownService {

    ProcurementBreakdownsResponse getBreakdowns(
            Long tenantId,
            Long companyId,
            LocalDate from,
            LocalDate to,
            Long requestedBranchId,
            boolean companyWide,
            String currency,
            int limit
    );
}
