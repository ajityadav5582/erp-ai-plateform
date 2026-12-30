package com.erpai.integration.payment.domain;

import com.erp.platform.shared.payment.PaymentProviderType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * Audit and idempotency log for inbound gateway webhook notifications.
 */
@Entity
@Table(
        name = "payment_webhook_events",
        indexes = {
                @Index(name = "idx_payment_webhook_events_provider_ref", columnList = "provider, provider_ref")
        }
)
@Getter
@Setter
public class PaymentWebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 32)
    private PaymentProviderType provider;

    @Column(name = "event_id", length = 255)
    private String eventId;

    @Column(name = "provider_ref", length = 255)
    private String providerRef;

    @Column(name = "signature_valid", nullable = false)
    private boolean signatureValid = false;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload_jsonb")
    private String payloadJsonb;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
