package com.erp.business.procurement.goodsreceipt.infrastructure.persistence;

import com.erp.business.procurement.goodsreceipt.domain.GoodsReceiptLandedCost;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface GoodsReceiptLandedCostRepository extends JpaRepository<GoodsReceiptLandedCost, Long> {
    List<GoodsReceiptLandedCost> findByTenantIdAndCompanyIdAndGoodsReceiptId(Long tenantId, Long companyId, Long goodsReceiptId);
}

