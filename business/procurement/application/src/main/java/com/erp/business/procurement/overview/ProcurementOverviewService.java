package com.erp.business.procurement.overview;

import com.erp.business.procurement.overview.dto.ProcurementOverviewResponse;

public interface ProcurementOverviewService {

    /**
     * Computes exact, non-truncated summary metrics across the procurement lifecycle
     * within the caller's tenant, company, branch scope, and permissions.
     */
    ProcurementOverviewResponse getOverviewSummary(Long tenantId, Long companyId, Long requestedBranchId);
}
