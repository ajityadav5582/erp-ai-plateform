package com.erp.business.hr.infrastructure.persistence.repository;

import com.erp.business.hr.infrastructure.persistence.entity.SalaryStructureLineEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SalaryStructureLineJpaRepository extends JpaRepository<SalaryStructureLineEntity, Long> {

    List<SalaryStructureLineEntity> findAllByTenantIdAndCompanyIdAndSalaryStructureIdOrderBySortOrderAsc(
            Long tenantId, Long companyId, Long salaryStructureId);

    void deleteAllByTenantIdAndCompanyIdAndSalaryStructureId(Long tenantId, Long companyId, Long salaryStructureId);
}
