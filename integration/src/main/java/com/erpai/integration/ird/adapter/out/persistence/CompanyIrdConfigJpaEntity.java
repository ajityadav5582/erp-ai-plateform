package com.erpai.integration.ird.adapter.out.persistence;

import com.erpai.integration.ird.domain.IrdEnvironment;
import com.erpai.integration.ird.domain.IrdVerificationStatus;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "company_ird_config")
public class CompanyIrdConfigJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "seller_pan", nullable = false, length = 9)
    private String sellerPan;

    @Column(name = "api_username", nullable = false, length = 128)
    private String apiUsername;

    @Column(name = "api_password_encrypted", nullable = false, length = 512)
    private String apiPasswordEncrypted;

    @Enumerated(EnumType.STRING)
    @Column(name = "environment", nullable = false, length = 16)
    private IrdEnvironment environment;

    @Column(name = "is_cbms_active", nullable = false)
    private boolean cbmsActive;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 32)
    private IrdVerificationStatus verificationStatus;

    @Column(name = "last_verified_at")
    private Instant lastVerifiedAt;

    @Column(name = "last_error_message", length = 1000)
    private String lastErrorMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public CompanyIrdConfigJpaEntity() {
    }

    // getters/setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public Long getCompanyId() { return companyId; }
    public void setCompanyId(Long companyId) { this.companyId = companyId; }
    public String getSellerPan() { return sellerPan; }
    public void setSellerPan(String sellerPan) { this.sellerPan = sellerPan; }
    public String getApiUsername() { return apiUsername; }
    public void setApiUsername(String apiUsername) { this.apiUsername = apiUsername; }
    public String getApiPasswordEncrypted() { return apiPasswordEncrypted; }
    public void setApiPasswordEncrypted(String apiPasswordEncrypted) { this.apiPasswordEncrypted = apiPasswordEncrypted; }
    public IrdEnvironment getEnvironment() { return environment; }
    public void setEnvironment(IrdEnvironment environment) { this.environment = environment; }
    public boolean isCbmsActive() { return cbmsActive; }
    public void setCbmsActive(boolean cbmsActive) { this.cbmsActive = cbmsActive; }
    public IrdVerificationStatus getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(IrdVerificationStatus verificationStatus) { this.verificationStatus = verificationStatus; }
    public Instant getLastVerifiedAt() { return lastVerifiedAt; }
    public void setLastVerifiedAt(Instant lastVerifiedAt) { this.lastVerifiedAt = lastVerifiedAt; }
    public String getLastErrorMessage() { return lastErrorMessage; }
    public void setLastErrorMessage(String lastErrorMessage) { this.lastErrorMessage = lastErrorMessage; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
