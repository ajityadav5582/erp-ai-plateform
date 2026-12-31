package com.erp.business.finance.application.cheque;

import com.erp.business.finance.domain.cheque.ChequePrintTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChequePrintTemplateRepository extends JpaRepository<ChequePrintTemplate, Long> {

    List<ChequePrintTemplate> findByTenantIdAndCompanyIdAndIsActiveTrueOrderByIsDefaultDescBankNameAsc(
            Long tenantId,
            Long companyId
    );

    List<ChequePrintTemplate> findByTenantIdAndCompanyIdOrderByIsDefaultDescBankNameAsc(
            Long tenantId,
            Long companyId
    );

    Optional<ChequePrintTemplate> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<ChequePrintTemplate> findFirstByTenantIdAndCompanyIdAndIsDefaultTrueAndIsActiveTrue(
            Long tenantId,
            Long companyId
    );

    boolean existsByTenantIdAndCompanyIdAndTemplateNameIgnoreCase(
            Long tenantId,
            Long companyId,
            String templateName
    );
}
