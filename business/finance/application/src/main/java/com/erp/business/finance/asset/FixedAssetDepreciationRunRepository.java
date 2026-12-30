package com.erp.business.finance.asset;

import com.erp.business.finance.domain.DepreciationRunStatus;
import com.erp.business.finance.domain.FixedAssetDepreciationRun;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FixedAssetDepreciationRunRepository extends JpaRepository<FixedAssetDepreciationRun, Long> {

    Optional<FixedAssetDepreciationRun> findByTenantIdAndCompanyIdAndId(
            Long tenantId, Long companyId, Long id);

    boolean existsByTenantIdAndCompanyIdAndAssetIdAndFiscalYearIdAndStatus(
            Long tenantId, Long companyId, Long assetId, Long fiscalYearId, DepreciationRunStatus status);

    List<FixedAssetDepreciationRun> findByTenantIdAndCompanyIdOrderByPeriodEndDateDescIdDesc(
            Long tenantId, Long companyId);
}
