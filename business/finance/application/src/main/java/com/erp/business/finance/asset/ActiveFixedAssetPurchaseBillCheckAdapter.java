package com.erp.business.finance.asset;

import com.erp.business.finance.domain.FixedAssetStatus;
import com.erp.platform.shared.finance.ActiveFixedAssetPurchaseBillCheckPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ActiveFixedAssetPurchaseBillCheckAdapter implements ActiveFixedAssetPurchaseBillCheckPort {

    private final FixedAssetRepository assetRepository;

    @Override
    public boolean hasActiveAssetForPurchaseBill(Long tenantId, Long companyId, Long purchaseBillId) {
        if (tenantId == null || companyId == null || purchaseBillId == null) {
            return false;
        }
        return assetRepository.existsByTenantIdAndCompanyIdAndLinkedPurchaseBillIdAndStatus(
                tenantId, companyId, purchaseBillId, FixedAssetStatus.ACTIVE);
    }
}
