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

    @org.springframework.data.jpa.repository.Query(
            "SELECT a FROM FixedAsset a WHERE a.tenantId = :tenantId AND a.companyId = :companyId "
            + "AND (a.branchId IS NULL OR a.branchId = :branchId)")
    List<FixedAsset> findByTenantIdAndCompanyIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId);

    @org.springframework.data.jpa.repository.Query(
            "SELECT a FROM FixedAsset a WHERE a.tenantId = :tenantId AND a.companyId = :companyId "
            + "AND a.depreciationPool = :pool AND a.status = :status "
            + "AND (a.branchId IS NULL OR a.branchId = :branchId)")
    List<FixedAsset> findByTenantIdAndCompanyIdAndDepreciationPoolAndStatusAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("pool") DepreciationPool pool,
            @org.springframework.data.repository.query.Param("status") FixedAssetStatus status,
            @org.springframework.data.repository.query.Param("branchId") Long branchId);
    List<FixedAsset> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId, FixedAssetStatus status);
    List<FixedAsset> findByTenantIdAndCompanyIdAndDepreciationPoolAndStatus(
            Long tenantId, Long companyId, DepreciationPool pool, FixedAssetStatus status);
    boolean existsByTenantIdAndCompanyIdAndAssetCode(Long tenantId, Long companyId, String assetCode);
    long countByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId, FixedAssetStatus status);
    boolean existsByTenantIdAndCompanyIdAndLinkedPurchaseBillIdAndStatus(
            Long tenantId, Long companyId, Long linkedPurchaseBillId, FixedAssetStatus status);
}

