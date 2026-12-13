package com.erp.business.pos.analytics;

import com.erp.business.pos.analytics.dto.PosIntelligenceDto.PosIntelligenceResponse;

import java.time.LocalDate;

public interface PosIntelligenceService {

    PosIntelligenceResponse getIntelligence(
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
