package com.erpai.integration.payment.application;

import com.erp.platform.shared.payment.PaymentSourceType;
import com.erp.platform.shared.payment.PaymentVerifiedEvent;
import com.erpai.integration.payment.adapter.out.persistence.TenantPaymentConfigRepository;
import com.erpai.integration.payment.domain.TenantPaymentConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.Optional;

/**
 * Stamps {@code lastVerifiedAt} on {@link TenantPaymentConfig} when an {@code ADMIN_SMOKE_TEST}
 * succeeds without triggering any business invoice, POS checkout, or GL voucher creation.
 */
@Component
@RequiredArgsConstructor
public class PaymentConfigVerificationListener {

    private final TenantPaymentConfigRepository configRepository;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPaymentVerified(PaymentVerifiedEvent event) {
        if (event == null || event.sourceType() != PaymentSourceType.ADMIN_SMOKE_TEST) {
            return;
        }
        Optional<TenantPaymentConfig> target = event.sourceId() != null
                ? configRepository.findByIdAndTenantIdAndCompanyId(
                        event.sourceId(), event.tenantId(), event.companyId())
                : configRepository.resolveEffectiveConfig(
                        event.tenantId(), event.companyId(), event.branchId(), event.provider());

        target.ifPresent(cfg -> {
            cfg.setLastVerifiedAt(event.verifiedAt() != null ? event.verifiedAt() : Instant.now());
            configRepository.save(cfg);
        });
    }
}
