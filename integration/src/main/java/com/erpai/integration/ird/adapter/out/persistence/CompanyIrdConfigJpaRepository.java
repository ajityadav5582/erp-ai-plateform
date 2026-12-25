package com.erpai.integration.ird.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CompanyIrdConfigJpaRepository extends JpaRepository<CompanyIrdConfigJpaEntity, Long> {
    Optional<CompanyIrdConfigJpaEntity> findByTenantIdAndCompanyId(Long tenantId, Long companyId);
    void deleteByTenantIdAndCompanyId(Long tenantId, Long companyId);
}
