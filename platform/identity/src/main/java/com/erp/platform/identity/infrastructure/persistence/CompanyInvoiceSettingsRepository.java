package com.erp.platform.identity.infrastructure.persistence;

import com.erp.platform.identity.domain.CompanyInvoiceSettings;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CompanyInvoiceSettingsRepository extends JpaRepository<CompanyInvoiceSettings, Long> {

    Optional<CompanyInvoiceSettings> findByTenantIdAndCompanyId(Long tenantId, Long companyId);

    boolean existsByTenantIdAndCompanyId(Long tenantId, Long companyId);

    @Query("""
        SELECT COUNT(s) FROM CompanyInvoiceSettings s
        WHERE s.tenantId = :tenantId AND s.companyId = :companyId
    """)
    Long countByTenantIdAndCompanyId(@Param("tenantId") Long tenantId, @Param("companyId") Long companyId);
}
