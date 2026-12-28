package com.erp.business.reports.vat.annex10;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Filed monthly VAT return (Nepal IRD Annex 10 / Schedule 10).
 * Scoped strictly to (tenantId, companyId) without branchId, because VAT returns
 * are filed once per legal entity / PAN per BS month across all branches.
 */
@Entity
@Table(
        name = "vat_returns",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_vat_returns_company_bs_period",
                        columnNames = {"tenant_id", "company_id", "bs_year", "bs_month"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_vat_returns_company_fy_period",
                        columnList = "tenant_id, company_id, fiscal_year_id, bs_year DESC, bs_month DESC"
                )
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class VatReturn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "fiscal_year_id", nullable = false)
    private Long fiscalYearId;

    @Column(name = "bs_year", nullable = false)
    private int bsYear;

    @Column(name = "bs_month", nullable = false)
    private int bsMonth;

    @Column(name = "period_start_date", nullable = false)
    private LocalDate periodStartDate;

    @Column(name = "period_end_date", nullable = false)
    private LocalDate periodEndDate;

    @Column(name = "submission_number", nullable = false, length = 100)
    private String submissionNumber;

    @Column(name = "filed_date", nullable = false)
    private LocalDate filedDate;

    @Column(name = "output_vat", nullable = false, precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal outputVat = BigDecimal.ZERO;

    @Column(name = "input_vat", nullable = false, precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal inputVat = BigDecimal.ZERO;

    @Column(name = "net_vat_payable", nullable = false, precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal netVatPayable = BigDecimal.ZERO;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "filed_by")
    private Long filedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
