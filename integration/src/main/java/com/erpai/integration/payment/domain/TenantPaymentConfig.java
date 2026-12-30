package com.erpai.integration.payment.domain;

import com.erp.platform.shared.payment.PaymentMode;
import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentQrMode;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/**
 * Per-tenant/company (and optional branch override) configuration for a centralized payment provider.
 */
@Entity
@Table(
        name = "tenant_payment_configs",
        indexes = {
                @Index(name = "idx_tenant_payment_configs_scope", columnList = "tenant_id, company_id, enabled")
        }
)
@Getter
@Setter
public class TenantPaymentConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "branch_id")
    private Long branchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 32)
    private PaymentProviderType provider;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 16)
    private PaymentMode mode = PaymentMode.SANDBOX;

    @Enumerated(EnumType.STRING)
    @Column(name = "qr_mode", nullable = false, length = 32)
    private PaymentQrMode qrMode = PaymentQrMode.DYNAMIC_API;

    @Column(name = "merchant_code", length = 128)
    private String merchantCode;

    @Column(name = "terminal_id", length = 128)
    private String terminalId;

    @Column(name = "api_username", length = 128)
    private String apiUsername;

    @Column(name = "encrypted_secret_key", length = 1024)
    private String encryptedSecretKey;

    @Column(name = "static_qr_payload", columnDefinition = "TEXT")
    private String staticQrPayload;

    @Column(name = "bank_account_name", length = 200)
    private String bankAccountName;

    @Column(name = "bank_account_number", length = 100)
    private String bankAccountNumber;

    @Column(name = "bank_name", length = 200)
    private String bankName;

    @Column(name = "clearing_account_id")
    private Long clearingAccountId;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = false;

    @Column(name = "last_verified_at")
    private Instant lastVerifiedAt;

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
}
