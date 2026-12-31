package com.erp.business.finance.domain.pdc;

import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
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

/**
 * Centralized Post-Dated Cheque (PDC) register entry in Finance.
 */
@Entity
@Table(
        name = "pdc_cheques",
        indexes = {
                @Index(name = "idx_pdc_cheques_scope_status_date",
                        columnList = "tenant_id, company_id, branch_id, status, cheque_date")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class PdcCheque extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_OPTIONAL;
    }

    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "fiscal_year_id")
    private Long fiscalYearId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 20)
    private PdcDirection direction;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 30)
    private PdcSourceType sourceType;

    @Column(name = "source_id")
    private Long sourceId;

    @NotBlank
    @Column(name = "cheque_number", nullable = false, length = 100)
    private String chequeNumber;

    @NotNull
    @Column(name = "cheque_date", nullable = false)
    private LocalDate chequeDate;

    @Column(name = "drawer_bank_name", length = 150)
    private String drawerBankName;

    @Column(name = "bank_branch", length = 150)
    private String bankBranch;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "party_type", nullable = false, length = 20)
    private PdcPartyType partyType;

    @Column(name = "party_id")
    private Long partyId;

    @NotBlank
    @Column(name = "party_name", nullable = false, length = 255)
    private String partyName;

    @Column(name = "deposit_account_id")
    private Long depositAccountId;

    @NotNull
    @Column(name = "amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Builder.Default
    @Column(name = "bounce_charges", nullable = false, precision = 18, scale = 2)
    private BigDecimal bounceCharges = ZERO;

    @Builder.Default
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PdcStatus status = PdcStatus.PENDING;

    @Column(name = "deposited_at")
    private Instant depositedAt;

    @Column(name = "cleared_at")
    private Instant clearedAt;

    @Column(name = "bounced_at")
    private Instant bouncedAt;

    @Column(name = "bounce_reason", length = 500)
    private String bounceReason;

    @Column(name = "remarks", columnDefinition = "TEXT")
    private String remarks;

    @Column(name = "pdc_voucher_id")
    private Long pdcVoucherId;

    @Column(name = "clearing_voucher_id")
    private Long clearingVoucherId;

    @Column(name = "bounce_voucher_id")
    private Long bounceVoucherId;

    @Column(name = "cheque_printed_at")
    private Instant chequePrintedAt;

    @Builder.Default
    @Column(name = "cheque_printed_count", nullable = false)
    private Integer chequePrintedCount = 0;

    @Column(name = "payee_name", length = 200)
    private String payeeName;

    @Builder.Default
    @Column(name = "ac_payee_only", nullable = false)
    private Boolean acPayeeOnly = true;

    public static PdcCheque create(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            PdcDirection direction,
            PdcSourceType sourceType,
            Long sourceId,
            String chequeNumber,
            LocalDate chequeDate,
            String drawerBankName,
            String bankBranch,
            PdcPartyType partyType,
            Long partyId,
            String partyName,
            Long depositAccountId,
            BigDecimal amount,
            String remarks,
            String actor
    ) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("PDC amount must be greater than zero");
        }
        if (chequeNumber == null || chequeNumber.isBlank()) {
            throw new IllegalArgumentException("Cheque number is required");
        }
        if (chequeDate == null) {
            throw new IllegalArgumentException("Cheque date is required");
        }
        if (partyName == null || partyName.isBlank()) {
            throw new IllegalArgumentException("Party name is required");
        }

        PdcCheque pdc = PdcCheque.builder()
                .branchId(branchId)
                .fiscalYearId(fiscalYearId)
                .direction(direction)
                .sourceType(sourceType != null ? sourceType : PdcSourceType.STANDALONE)
                .sourceId(sourceId)
                .chequeNumber(chequeNumber.trim())
                .chequeDate(chequeDate)
                .drawerBankName(trimToNull(drawerBankName))
                .bankBranch(trimToNull(bankBranch))
                .partyType(partyType != null ? partyType : PdcPartyType.OTHER)
                .partyId(partyId)
                .partyName(partyName.trim())
                .depositAccountId(depositAccountId)
                .amount(amount.setScale(2, RoundingMode.HALF_UP))
                .bounceCharges(ZERO)
                .status(PdcStatus.PENDING)
                .remarks(trimToNull(remarks))
                .build();
        pdc.assignScope(tenantId, companyId);
        pdc.setCreatedBy(actor);
        return pdc;
    }

    public void markDeposited(Long bankAccountId, Instant depositedAt, String remarks, String actor) {
        if (this.status != PdcStatus.PENDING) {
            throw new IllegalStateException("Only a PENDING PDC can be marked as DEPOSITED (current: " + this.status + ")");
        }
        if (bankAccountId != null) {
            this.depositAccountId = bankAccountId;
        }
        this.status = PdcStatus.DEPOSITED;
        this.depositedAt = depositedAt != null ? depositedAt : Instant.now();
        if (remarks != null && !remarks.isBlank()) {
            this.remarks = appendRemark(this.remarks, remarks.trim());
        }
        this.setUpdatedBy(actor);
    }

    public void markCleared(Long bankAccountId, Long clearingVoucherId, Instant clearedAt, String actor) {
        if (this.status != PdcStatus.PENDING && this.status != PdcStatus.DEPOSITED) {
            throw new IllegalStateException("Only PENDING or DEPOSITED PDC can be cleared (current: " + this.status + ")");
        }
        if (bankAccountId != null) {
            this.depositAccountId = bankAccountId;
        }
        this.clearingVoucherId = clearingVoucherId;
        this.status = PdcStatus.CLEARED;
        this.clearedAt = clearedAt != null ? clearedAt : Instant.now();
        this.setUpdatedBy(actor);
    }

    public void markBounced(String reason, BigDecimal charges, Long bounceVoucherId, Instant bouncedAt, String actor) {
        if (this.status != PdcStatus.PENDING && this.status != PdcStatus.DEPOSITED) {
            throw new IllegalStateException("Only PENDING or DEPOSITED PDC can be bounced (current: " + this.status + ")");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Bounce reason is required");
        }
        BigDecimal safeCharges = charges != null && charges.signum() >= 0
                ? charges.setScale(2, RoundingMode.HALF_UP)
                : ZERO;
        this.status = PdcStatus.BOUNCED;
        this.bounceReason = reason.trim();
        this.bounceCharges = safeCharges;
        this.bounceVoucherId = bounceVoucherId;
        this.bouncedAt = bouncedAt != null ? bouncedAt : Instant.now();
        this.setUpdatedBy(actor);
    }

    public void markCancelled(String reason, Long reversalVoucherId, String actor) {
        if (this.status != PdcStatus.PENDING) {
            throw new IllegalStateException("Only PENDING PDC can be cancelled (current: " + this.status + ")");
        }
        this.status = PdcStatus.CANCELLED;
        this.bounceVoucherId = reversalVoucherId;
        if (reason != null && !reason.isBlank()) {
            this.bounceReason = reason.trim();
        }
        this.setUpdatedBy(actor);
    }

    public void recordChequePrinted(String payeeOverride, Boolean acPayeeOnly, String actor) {
        this.chequePrintedAt = Instant.now();
        this.chequePrintedCount = (this.chequePrintedCount != null ? this.chequePrintedCount : 0) + 1;
        if (payeeOverride != null && !payeeOverride.isBlank()) {
            this.payeeName = payeeOverride.trim();
        }
        if (acPayeeOnly != null) {
            this.acPayeeOnly = acPayeeOnly;
        }
        if (actor != null && !actor.isBlank()) {
            this.setUpdatedBy(actor);
        }
    }

    private static String trimToNull(String value) {
        return value != null && !value.isBlank() ? value.trim() : null;
    }

    private static String appendRemark(String existing, String addition) {
        return (existing == null || existing.isBlank()) ? addition : existing + " | " + addition;
    }
}
