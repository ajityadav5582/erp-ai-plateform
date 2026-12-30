package com.erpai.integration.payment.adapter.out.persistence;

import com.erp.platform.shared.payment.PaymentProviderType;
import com.erpai.integration.payment.domain.TenantPaymentConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TenantPaymentConfigRepository extends JpaRepository<TenantPaymentConfig, Long> {

    Optional<TenantPaymentConfig> findByTenantIdAndCompanyIdAndBranchIdAndProvider(
            Long tenantId, Long companyId, Long branchId, PaymentProviderType provider);

    Optional<TenantPaymentConfig> findByTenantIdAndCompanyIdAndBranchIdIsNullAndProvider(
            Long tenantId, Long companyId, PaymentProviderType provider);

    List<TenantPaymentConfig> findByTenantIdAndCompanyIdOrderByBranchIdAscProviderAsc(Long tenantId, Long companyId);

    Optional<TenantPaymentConfig> findByIdAndTenantIdAndCompanyId(Long id, Long tenantId, Long companyId);

    /**
     * Resolves branch-specific override first, then falls back to company default (branch_id IS NULL).
     */
    default Optional<TenantPaymentConfig> resolveEffectiveConfig(
            Long tenantId, Long companyId, Long branchId, PaymentProviderType provider) {
        if (branchId != null) {
            Optional<TenantPaymentConfig> branchConfig =
                    findByTenantIdAndCompanyIdAndBranchIdAndProvider(tenantId, companyId, branchId, provider);
            if (branchConfig.isPresent()) {
                return branchConfig;
            }
        }
        return findByTenantIdAndCompanyIdAndBranchIdIsNullAndProvider(tenantId, companyId, provider);
    }
}
