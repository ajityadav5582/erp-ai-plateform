package com.erp.business.finance.service;

import com.erp.business.finance.dto.CompanyFinanceConfigResponse;
import com.erp.business.finance.dto.UpdateFinanceConfigRequest;

public interface CompanyFinanceConfigService {

    CompanyFinanceConfigResponse getConfig(Long tenantId, Long companyId);

    CompanyFinanceConfigResponse updateConfig(Long tenantId, Long companyId, UpdateFinanceConfigRequest request, String actor);
}

