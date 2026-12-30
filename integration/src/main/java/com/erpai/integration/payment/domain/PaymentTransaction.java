package com.erpai.integration.payment.domain;

import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentSourceType;
import com.erp.platform.shared.payment.PaymentStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Centralized payment transaction intent and verification state.
 */
@Entity
@Table(
        name = "payment_transactions",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_payment_transactions_idempotency", columnNames = "idempotency_key"),
                @UniqueConstraint(name = "uq_payment_transactions_internal_ref", columnNames = "internal_ref")
        },
        indexes = {
                @Index(name = "idx_payment_transactions_scope_status", columnList = "tenant_id, company_id, branch_id, status"),
                @Index(name = "idx_payment_transactions_source", columnList = "tenant_id, company_id, source_type, source_id"),
                @Index(name = "idx_payment_transactions_provider_ref", columnList = "provider, provider_ref")
        }
)
@Getter
@Setter
public class PaymentTransaction {

    private static final Map<PaymentStatus, Set<PaymentStatus>> ALLOWED_TRANSITIONS = Map.of(
            PaymentStatus.INITIATED, EnumSet.of(
                    PaymentStatus.INITIATED, PaymentStatus.PENDING, PaymentStatus.CONFIRMED,
                    PaymentStatus.FAILED, PaymentStatus.EXPIRED, PaymentStatus.CANCELLED),
            PaymentStatus.PENDING, EnumSet.of(
                    PaymentStatus.PENDING, PaymentStatus.CONFIRMED,
                    PaymentStatus.FAILED, PaymentStatus.EXPIRED, PaymentStatus.CANCELLED),
            PaymentStatus.CONFIRMED, EnumSet.of(PaymentStatus.REFUNDED),
            PaymentStatus.FAILED, EnumSet.noneOf(PaymentStatus.class),
            PaymentStatus.EXPIRED, EnumSet.noneOf(PaymentStatus.class),
            PaymentStatus.CANCELLED, EnumSet.noneOf(PaymentStatus.class),
            PaymentStatus.REFUNDED, EnumSet.noneOf(PaymentStatus.class)
    );

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 32)
    private PaymentProviderType provider;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 32)
    private PaymentSourceType sourceType;

    @Column(name = "source_id")
    private Long sourceId;

    @Column(name = "internal_ref", nullable = false, length = 128)
    private String internalRef;

    @Column(name = "provider_ref", length = 255)
    private String providerRef;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "NPR";

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private PaymentStatus status = PaymentStatus.INITIATED;

    @Column(name = "qr_payload", columnDefinition = "TEXT")
    private String qrPayload;

    @Column(name = "redirect_url", columnDefinition = "TEXT")
    private String redirectUrl;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_request_sanitized")
    private String rawRequestSanitized;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_response_sanitized")
    private String rawResponseSanitized;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "created_by", length = 255)
    private String createdBy;

    @Column(name = "updated_by", length = 255)
    private String updatedBy;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
        if (version == null) {
            version = 0L;
        }
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    /**
     * Transitions transaction status while enforcing valid payment state-machine rules.
     */
    public void transitionTo(PaymentStatus targetStatus, String newProviderRef, String sanitizedResponse, Instant eventTime) {
        if (targetStatus == null) {
            throw new ConflictException("Target payment status cannot be null");
        }
        Set<PaymentStatus> allowed = ALLOWED_TRANSITIONS.getOrDefault(this.status, EnumSet.noneOf(PaymentStatus.class));
        if (!allowed.contains(targetStatus)) {
            throw new ConflictException(
                    "Invalid payment status transition from " + this.status + " to " + targetStatus
                            + " for internalRef " + this.internalRef);
        }
        this.status = targetStatus;
        if (newProviderRef != null && !newProviderRef.isBlank()) {
            this.providerRef = newProviderRef;
        }
        if (sanitizedResponse != null) {
            this.rawResponseSanitized = sanitizedResponse;
        }
        if (targetStatus == PaymentStatus.CONFIRMED && this.verifiedAt == null) {
            this.verifiedAt = eventTime != null ? eventTime : Instant.now();
        }
    }
}
