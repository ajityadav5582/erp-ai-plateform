package com.erpai.integration.ird.port.out;

import com.erpai.integration.ird.domain.CompanyIrdConfig;
import java.util.Optional;

public interface CompanyIrdConfigRepositoryPort {
    Optional<CompanyIrdConfig> findByTenantIdAndCompanyId(Long tenantId, Long companyId);
    CompanyIrdConfig save(CompanyIrdConfig config);
    void deleteByTenantIdAndCompanyId(Long tenantId, Long companyId);
}
