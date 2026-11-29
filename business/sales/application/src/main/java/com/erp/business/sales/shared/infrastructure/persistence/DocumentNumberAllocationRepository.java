package com.erp.business.sales.shared.infrastructure.persistence;

import com.erp.business.sales.shared.domain.DocumentNumberAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface DocumentNumberAllocationRepository extends JpaRepository<DocumentNumberAllocation, Long> {

    Optional<DocumentNumberAllocation> findByTenantIdAndCompanyIdAndDocumentTypeAndIdempotencyKey(
            Long tenantId, Long companyId, String documentType, String idempotencyKey);
}
