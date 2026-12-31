package com.erp.business.hr.infrastructure.persistence.repository;

import com.erp.business.hr.infrastructure.persistence.entity.PayrollTaxSlabEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PayrollTaxSlabJpaRepository extends JpaRepository<PayrollTaxSlabEntity, Long> {

    List<PayrollTaxSlabEntity> findAllByTenantIdAndCompanyIdAndFiscalYearLabelAndMaritalStatusOrderBySortOrderAsc(
            Long tenantId, Long companyId, String fiscalYearLabel, String maritalStatus);

    List<PayrollTaxSlabEntity> findAllByTenantIdIsNullAndCompanyIdIsNullAndFiscalYearLabelAndMaritalStatusOrderBySortOrderAsc(
            String fiscalYearLabel, String maritalStatus);

    void deleteAllByTenantIdAndCompanyIdAndFiscalYearLabelAndMaritalStatus(
            Long tenantId, Long companyId, String fiscalYearLabel, String maritalStatus);
}
