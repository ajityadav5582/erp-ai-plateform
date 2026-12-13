package com.erp.business.finance.domain;

import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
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
import java.util.ArrayList;
import java.util.List;

/**
 * Double-Entry Journal Voucher (गोश्वारा भौचर - JV).
 * Root aggregate of general ledger transactions in Nepal Accounting System.
 */
@Entity
@Table(
        name = "journal_vouchers",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_journal_vouchers_number",
                        columnNames = {"tenant_id", "company_id", "voucher_number"}
                )
        },
        indexes = {
                @Index(name = "idx_journal_vouchers_scope", columnList = "tenant_id, company_id"),
                @Index(name = "idx_journal_vouchers_date", columnList = "tenant_id, company_id, voucher_date"),
                @Index(name = "idx_journal_vouchers_status", columnList = "tenant_id, company_id, status"),
                @Index(name = "idx_journal_vouchers_fiscal", columnList = "tenant_id, company_id, fiscal_year_id"),
                @Index(name = "idx_journal_vouchers_source", columnList = "tenant_id, company_id, source_module, source_reference")
        }
)
@Getter
@Setter(AccessLevel.PACKAGE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true, exclude = "lines")
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
@SuppressWarnings("serial")
public class JournalVoucher extends TenantScopedEntity<Long> implements BranchScoped {

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_REQUIRED;
    }


    private static final long serialVersionUID = 1L;
    private static final int MONEY_SCALE = 4;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    @NotBlank(message = "Voucher number is required")
    @Column(name = "voucher_number", nullable = false, length = 60)
    private String voucherNumber;

    @NotNull(message = "Voucher type is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "voucher_type", nullable = false, length = 20)
    private JournalVoucherType voucherType;

    @NotNull(message = "Voucher date is required")
    @Column(name = "voucher_date", nullable = false)
    private LocalDate voucherDate;

    @NotBlank(message = "Voucher date (BS) is required")
    @Column(name = "voucher_date_np", nullable = false, length = 20)
    private String voucherDateNp;

    @Column(name = "fiscal_year_id")
    private Long fiscalYearId;

    @Column(name = "branch_id")
    private Long branchId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private JournalVoucherStatus status = JournalVoucherStatus.DRAFT;

    @Builder.Default
    @Column(name = "total_debit", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalDebit = ZERO;

    @Builder.Default
    @Column(name = "total_credit", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalCredit = ZERO;

    @NotBlank(message = "Narration is mandatory in Nepal accounting")
    @Column(name = "narration", nullable = false, columnDefinition = "TEXT")
    private String narration;

    @Builder.Default
    @Column(name = "source_module", nullable = false, length = 30)
    private String sourceModule = "MANUAL";

    @Column(name = "source_reference", length = 100)
    private String sourceReference;

    @Column(name = "posted_at")
    private Instant postedAt;

    @Column(name = "posted_by", length = 100)
    private String postedBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by", length = 100)
    private String cancelledBy;

    @Column(name = "cancellation_reason", columnDefinition = "TEXT")
    private String cancellationReason;

    @Builder.Default
    @OneToMany(mappedBy = "journalVoucher", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNumber ASC")
    private List<JournalVoucherLine> lines = new ArrayList<>();

    public static JournalVoucher createDraft(Long tenantId, Long companyId, String voucherNumber,
                                             JournalVoucherType voucherType, LocalDate voucherDate,
                                             Long fiscalYearId, Long branchId, String narration,
                                             String sourceModule, String sourceReference) {
        LocalDate date = voucherDate != null ? voucherDate : LocalDate.now();
        String bsDate = NepaliDateConverter.format(date);

        if (narration == null || narration.trim().isBlank()) {
            throw new IllegalArgumentException("Narration (कैफियत) is mandatory for double entry vouchers");
        }
        JournalVoucher voucher = JournalVoucher.builder()
                .voucherNumber(voucherNumber)
                .voucherType(voucherType != null ? voucherType : JournalVoucherType.JOURNAL)
                .voucherDate(date)
                .voucherDateNp(bsDate)
                .fiscalYearId(fiscalYearId)
                .branchId(branchId)
                .status(JournalVoucherStatus.DRAFT)
                .narration(narration.trim())
                .sourceModule(sourceModule != null ? sourceModule.trim() : "MANUAL")
                .sourceReference(sourceReference != null ? sourceReference.trim() : null)
                .totalDebit(ZERO)
                .totalCredit(ZERO)
                .build();
        voucher.assignScope(tenantId, companyId);
        return voucher;
    }

    public void addLine(JournalVoucherLine line) {
        if (this.status != JournalVoucherStatus.DRAFT) {
            throw new IllegalStateException("Cannot add lines to a " + this.status + " voucher");
        }
        line.setJournalVoucher(this);
        line.assignScope(this.getTenantId(), this.getCompanyId());
        this.lines.add(line);
        recalculateTotals();
    }

    public void recalculateTotals() {
        BigDecimal sumDebit = ZERO;
        BigDecimal sumCredit = ZERO;
        for (JournalVoucherLine line : this.lines) {
            if (line.getDebitAmount() != null) {
                sumDebit = sumDebit.add(line.getDebitAmount());
            }
            if (line.getCreditAmount() != null) {
                sumCredit = sumCredit.add(line.getCreditAmount());
            }
        }
        this.totalDebit = sumDebit.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.totalCredit = sumCredit.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    public void post(String actor) {
        if (this.status != JournalVoucherStatus.DRAFT) {
            throw new IllegalStateException("Voucher is already " + this.status);
        }
        if (this.lines.isEmpty()) {
            throw new IllegalStateException("Cannot post a voucher with zero line items");
        }
        recalculateTotals();
        if (this.totalDebit.compareTo(this.totalCredit) != 0) {
            BigDecimal diff = this.totalDebit.subtract(this.totalCredit).abs().setScale(2, RoundingMode.HALF_UP);
            throw new IllegalStateException(String.format(
                    "Voucher is out of balance by NPR %s. Total Debit (NPR %s) must equal Total Credit (NPR %s). (भौचर सन्तुलित छैन - कुल डेबिट र क्रेडिट बराबर हुनुपर्छ)",
                    diff, this.totalDebit.setScale(2, RoundingMode.HALF_UP), this.totalCredit.setScale(2, RoundingMode.HALF_UP)));
        }
        if (this.totalDebit.signum() <= 0) {
            throw new IllegalStateException("Voucher amount must be greater than zero / भौचर रकम शून्य भन्दा बढी हुनुपर्छ");
        }
        this.status = JournalVoucherStatus.POSTED;
        this.postedAt = Instant.now();
        this.postedBy = (actor != null && !actor.isBlank()) ? actor : "system";
    }

    public void cancel(String actor, String reason) {
        if (this.status == JournalVoucherStatus.CANCELLED) {
            throw new IllegalStateException("Voucher is already CANCELLED");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A cancellation reason is required");
        }
        this.status = JournalVoucherStatus.CANCELLED;
        this.cancelledAt = Instant.now();
        this.cancelledBy = (actor != null && !actor.isBlank()) ? actor : "system";
        this.cancellationReason = reason.trim();
    }
}

