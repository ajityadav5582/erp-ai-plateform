package com.erp.business.finance.domain;

import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Line item of a double-entry Journal Voucher.
 */
@Entity
@Table(
        name = "journal_voucher_lines",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_journal_voucher_lines_line",
                        columnNames = {"tenant_id", "company_id", "journal_voucher_id", "line_number"}
                )
        },
        indexes = {
                @Index(name = "idx_jvl_account_search", columnList = "tenant_id, company_id, account_id"),
                @Index(name = "idx_jvl_voucher", columnList = "tenant_id, company_id, journal_voucher_id"),
                @Index(name = "idx_jvl_subledger", columnList = "tenant_id, company_id, subledger_type, subledger_id")
        }
)
@Getter
@Setter(AccessLevel.PACKAGE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true, exclude = {"journalVoucher", "account"})
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class JournalVoucherLine extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;
    private static final int MONEY_SCALE = 4;

    @Setter
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "journal_voucher_id", nullable = false)
    private JournalVoucher journalVoucher;

    @Column(name = "line_number", nullable = false)
    private Integer lineNumber;

    @NotNull(message = "Account is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Builder.Default
    @Column(name = "debit_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal debitAmount = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    @Builder.Default
    @Column(name = "credit_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal creditAmount = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "subledger_type", nullable = false, length = 30)
    private SubledgerType subledgerType = SubledgerType.NONE;

    @Column(name = "subledger_id")
    private Long subledgerId;

    @Column(name = "subledger_name", length = 255)
    private String subledgerName;

    @Column(name = "narration", length = 500)
    private String narration;

    @Column(name = "reference_no", length = 100)
    private String referenceNo;

    @Builder.Default
    @Column(name = "is_reconciled", nullable = false)
    private Boolean isReconciled = false;

    @Column(name = "cleared_at")
    private LocalDate clearedAt;

    @Column(name = "bank_reference", length = 100)
    private String bankReference;

    @Column(name = "reconciled_by", length = 100)
    private String reconciledBy;

    @Column(name = "reconciled_at")
    private java.time.Instant reconciledAt;

    public void markReconciled(LocalDate clearedDate, String bankReference, String actor) {
        this.isReconciled = true;
        this.clearedAt = clearedDate != null ? clearedDate : LocalDate.now();
        this.bankReference = bankReference != null && !bankReference.isBlank() ? bankReference.trim() : null;
        this.reconciledBy = actor != null && !actor.isBlank() ? actor.trim() : "system";
        this.reconciledAt = java.time.Instant.now();
    }

    public void unmarkReconciled() {
        this.isReconciled = false;
        this.clearedAt = null;
        this.bankReference = null;
        this.reconciledBy = null;
        this.reconciledAt = null;
    }

    public void assignBankReference(String bankReference) {
        this.bankReference = bankReference != null && !bankReference.isBlank() ? bankReference.trim() : null;
    }

    public static JournalVoucherLine ofDebit(int lineNumber, Account account, BigDecimal amount,
                                             SubledgerType subledgerType, Long subledgerId,
                                             String subledgerName, String narration, String referenceNo) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Debit amount must be greater than zero");
        }
        return JournalVoucherLine.builder()
                .lineNumber(lineNumber)
                .account(account)
                .debitAmount(amount.setScale(MONEY_SCALE, RoundingMode.HALF_UP))
                .creditAmount(BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP))
                .subledgerType(subledgerType != null ? subledgerType : SubledgerType.NONE)
                .subledgerId(subledgerId)
                .subledgerName(subledgerName)
                .narration(narration)
                .referenceNo(referenceNo)
                .build();
    }

    public static JournalVoucherLine ofCredit(int lineNumber, Account account, BigDecimal amount,
                                              SubledgerType subledgerType, Long subledgerId,
                                              String subledgerName, String narration, String referenceNo) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Credit amount must be greater than zero");
        }
        return JournalVoucherLine.builder()
                .lineNumber(lineNumber)
                .account(account)
                .debitAmount(BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP))
                .creditAmount(amount.setScale(MONEY_SCALE, RoundingMode.HALF_UP))
                .subledgerType(subledgerType != null ? subledgerType : SubledgerType.NONE)
                .subledgerId(subledgerId)
                .subledgerName(subledgerName)
                .narration(narration)
                .referenceNo(referenceNo)
                .build();
    }
}

