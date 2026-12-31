package com.erp.business.hr.infrastructure.persistence.repository;

import com.erp.business.hr.infrastructure.persistence.entity.SalaryStructureEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SalaryStructureJpaRepository extends JpaRepository<SalaryStructureEntity, Long> {

    List<SalaryStructureEntity> findAllByTenantIdAndCompanyIdOrderByCodeAsc(Long tenantId, Long companyId);

    Optional<SalaryStructureEntity> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    boolean existsByTenantIdAndCompanyIdAndCodeIgnoreCase(Long tenantId, Long companyId, String code);
}
