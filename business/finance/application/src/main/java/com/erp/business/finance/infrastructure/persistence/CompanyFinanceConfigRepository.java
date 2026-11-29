package com.erp.business.finance.infrastructure.persistence;

import com.erp.business.finance.domain.CompanyFinanceConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CompanyFinanceConfigRepository extends JpaRepository<CompanyFinanceConfig, Long> {

    Optional<CompanyFinanceConfig> findByTenantIdAndCompanyId(Long tenantId, Long companyId);

    boolean existsByTenantIdAndCompanyId(Long tenantId, Long companyId);
}

