package com.erpai.integration.payment.adapter.out.persistence;

import com.erp.platform.shared.payment.PaymentProviderType;
import com.erpai.integration.payment.domain.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

    Optional<PaymentTransaction> findByIdempotencyKey(String idempotencyKey);

    Optional<PaymentTransaction> findByTenantIdAndCompanyIdAndInternalRef(Long tenantId, Long companyId, String internalRef);

    Optional<PaymentTransaction> findByInternalRef(String internalRef);

    Optional<PaymentTransaction> findByProviderAndProviderRef(PaymentProviderType provider, String providerRef);
}
