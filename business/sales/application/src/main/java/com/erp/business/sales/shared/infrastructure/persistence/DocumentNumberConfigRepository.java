package com.erp.business.sales.shared.infrastructure.persistence;

import com.erp.business.sales.shared.domain.DocumentNumberConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface DocumentNumberConfigRepository extends JpaRepository<DocumentNumberConfig, Long> {

    Optional<DocumentNumberConfig> findByTenantIdAndCompanyIdAndBranchIdAndDocumentType(
            Long tenantId, Long companyId, Long branchId, String documentType);

    Optional<DocumentNumberConfig> findByTenantIdAndCompanyIdAndBranchIdIsNullAndDocumentType(
            Long tenantId, Long companyId, String documentType);
}
