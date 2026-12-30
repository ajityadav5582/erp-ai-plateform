package com.erpai.integration.payment.adapter.out.persistence;

import com.erp.platform.shared.payment.PaymentProviderType;
import com.erpai.integration.payment.domain.PaymentWebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PaymentWebhookEventRepository extends JpaRepository<PaymentWebhookEvent, Long> {

    Optional<PaymentWebhookEvent> findByProviderAndEventId(PaymentProviderType provider, String eventId);
}
