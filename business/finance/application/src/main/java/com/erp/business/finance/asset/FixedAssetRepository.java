package com.erp.business.finance.asset;

import com.erp.business.finance.domain.DepreciationPool;
import com.erp.business.finance.domain.FixedAsset;
import com.erp.business.finance.domain.FixedAssetStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FixedAssetRepository extends JpaRepository<FixedAsset, Long> {
    Optional<FixedAsset> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);
    Optional<FixedAsset> findByTenantIdAndCompanyIdAndAssetCode(Long tenantId, Long companyId, String assetCode);
    List<FixedAsset> findByTenantIdAndCompanyId(Long tenantId, Long companyId);
    List<FixedAsset> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId, FixedAssetStatus status);
    List<FixedAsset> findByTenantIdAndCompanyIdAndDepreciationPoolAndStatus(
            Long tenantId, Long companyId, DepreciationPool pool, FixedAssetStatus status);
    boolean existsByTenantIdAndCompanyIdAndAssetCode(Long tenantId, Long companyId, String assetCode);
    long countByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId, FixedAssetStatus status);
}

