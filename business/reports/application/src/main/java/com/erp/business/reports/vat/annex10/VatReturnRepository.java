package com.erp.business.reports.vat.annex10;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VatReturnRepository extends JpaRepository<VatReturn, Long> {

    List<VatReturn> findByTenantIdAndCompanyIdOrderByBsYearDescBsMonthDesc(Long tenantId, Long companyId);

    List<VatReturn> findByTenantIdAndCompanyIdAndFiscalYearIdOrderByBsYearDescBsMonthDesc(
            Long tenantId, Long companyId, Long fiscalYearId);

    boolean existsByTenantIdAndCompanyIdAndBsYearAndBsMonth(
            Long tenantId, Long companyId, int bsYear, int bsMonth);
}
