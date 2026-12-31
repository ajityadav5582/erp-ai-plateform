package com.erp.business.hr.infrastructure.persistence.repository;

import com.erp.business.hr.infrastructure.persistence.entity.PayrollConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PayrollConfigJpaRepository extends JpaRepository<PayrollConfigEntity, Long> {

    Optional<PayrollConfigEntity> findByTenantIdAndCompanyIdAndBranchId(Long tenantId, Long companyId, Long branchId);

    Optional<PayrollConfigEntity> findByTenantIdAndCompanyIdAndBranchIdIsNull(Long tenantId, Long companyId);
}
