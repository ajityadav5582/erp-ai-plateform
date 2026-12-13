package com.erp.business.procurement.analytics;

import com.erp.business.procurement.analytics.dto.ProcurementIntelligenceDto.ProcurementIntelligenceResponse;

import java.time.LocalDate;

public interface ProcurementIntelligenceService {

    ProcurementIntelligenceResponse getIntelligence(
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
