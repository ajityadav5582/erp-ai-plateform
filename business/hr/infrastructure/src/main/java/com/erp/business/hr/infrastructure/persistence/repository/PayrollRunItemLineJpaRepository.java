package com.erp.business.hr.infrastructure.persistence.repository;

import com.erp.business.hr.infrastructure.persistence.entity.PayrollRunItemLineEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface PayrollRunItemLineJpaRepository extends JpaRepository<PayrollRunItemLineEntity, Long> {

    List<PayrollRunItemLineEntity> findAllByTenantIdAndCompanyIdAndPayrollRunItemIdInOrderByIdAsc(
            Long tenantId, Long companyId, Collection<Long> payrollRunItemIds);

    void deleteAllByTenantIdAndCompanyIdAndPayrollRunItemIdIn(
            Long tenantId, Long companyId, Collection<Long> payrollRunItemIds);
}
