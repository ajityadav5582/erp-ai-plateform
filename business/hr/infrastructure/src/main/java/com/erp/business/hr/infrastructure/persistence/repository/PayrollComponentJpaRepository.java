package com.erp.business.hr.infrastructure.persistence.repository;

import com.erp.business.hr.infrastructure.persistence.entity.PayrollComponentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PayrollComponentJpaRepository extends JpaRepository<PayrollComponentEntity, Long> {

    List<PayrollComponentEntity> findAllByTenantIdAndCompanyIdOrderByCodeAsc(Long tenantId, Long companyId);

    Optional<PayrollComponentEntity> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    boolean existsByTenantIdAndCompanyIdAndCodeIgnoreCase(Long tenantId, Long companyId, String code);
}
