package com.erp.business.finance.domain.loan;

import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import java.time.LocalDate;

@Entity
@Table(
        name = "loans",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_loans_tenant_company_number",
                        columnNames = {"tenant_id", "company_id", "loan_number"}
                )
        },
        indexes = {
                @Index(name = "idx_loans_scope_status", columnList = "tenant_id, company_id, branch_id, status")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class Loan extends TenantScopedEntity<Long> implements BranchScoped {

    private static final long serialVersionUID = 1L;
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_OPTIONAL;
    }

    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "fiscal_year_id")
    private Long fiscalYearId;

    @NotBlank
    @Size(max = 40)
    @Column(name = "loan_number", nullable = false, length = 40)
    private String loanNumber;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "lender_type", nullable = false, length = 20)
    private LenderType lenderType;

    @NotBlank
    @Size(max = 200)
    @Column(name = "lender_name", nullable = false, length = 200)
    private String lenderName;

    @Size(max = 30)
    @Column(name = "lender_pan", length = 30)
    private String lenderPan;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "loan_type", nullable = false, length = 30)
    private LoanType loanType;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "disbursement_mode", nullable = false, length = 30)
    private DisbursementMode disbursementMode;

    @Column(name = "ledger_account_id")
    private Long ledgerAccountId;

    @Column(name = "linked_purchase_bill_id")
    private Long linkedPurchaseBillId;

    @NotNull
    @Column(name = "principal_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal principalAmount;

    @NotNull
    @Column(name = "outstanding_principal", nullable = false, precision = 19, scale = 2)
    private BigDecimal outstandingPrincipal;

    @Column(name = "sanctioned_limit", precision = 19, scale = 2)
    private BigDecimal sanctionedLimit;

    @NotNull
    @Builder.Default
    @Column(name = "processing_fee", nullable = false, precision = 19, scale = 2)
    private BigDecimal processingFee = ZERO_MONEY;

    @NotNull
    @Builder.Default
    @Column(name = "base_rate", nullable = false, precision = 8, scale = 4)
    private BigDecimal baseRate = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @NotNull
    @Builder.Default
    @Column(name = "premium_rate", nullable = false, precision = 8, scale = 4)
    private BigDecimal premiumRate = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @NotNull
    @Column(name = "annual_interest_rate", nullable = false, precision = 8, scale = 4)
    private BigDecimal annualInterestRate;

    @NotNull
    @Builder.Default
    @Column(name = "tenure_months", nullable = false)
    private Integer tenureMonths = 0;

    @NotNull
    @Builder.Default
    @Column(name = "instalments_paid_opening", nullable = false)
    private Integer instalmentsPaidOpening = 0;

    @NotNull
    @Column(name = "disbursement_date", nullable = false)
    private LocalDate disbursementDate;

    @Column(name = "first_due_date")
    private LocalDate firstDueDate;

    @NotNull
    @Builder.Default
    @Column(name = "emi_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal emiAmount = ZERO_MONEY;

    @NotNull
    @Builder.Default
    @Column(name = "withhold_tds_on_interest", nullable = false)
    private Boolean withholdTdsOnInterest = false;

    @NotNull
    @Builder.Default
    @Column(name = "tds_rate", nullable = false, precision = 6, scale = 2)
    private BigDecimal tdsRate = ZERO_MONEY;

    @NotBlank
    @Builder.Default
    @Size(max = 10)
    @Column(name = "currency_code", nullable = false, length = 10)
    private String currencyCode = "NPR";

    @NotNull
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private LoanStatus status = LoanStatus.ACTIVE;

    @Size(max = 1000)
    @Column(name = "notes", length = 1000)
    private String notes;

    public static Loan create(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            String loanNumber,
            LenderType lenderType,
            String lenderName,
            String lenderPan,
            LoanType loanType,
            DisbursementMode disbursementMode,
            Long ledgerAccountId,
            Long linkedPurchaseBillId,
            BigDecimal principalAmount,
            BigDecimal outstandingPrincipal,
            BigDecimal sanctionedLimit,
            BigDecimal processingFee,
            BigDecimal baseRate,
            BigDecimal premiumRate,
            BigDecimal annualInterestRate,
            Integer tenureMonths,
            Integer instalmentsPaidOpening,
            LocalDate disbursementDate,
            LocalDate firstDueDate,
            BigDecimal emiAmount,
            boolean withholdTdsOnInterest,
            BigDecimal tdsRate,
            String currencyCode,
            String notes,
            String actor
    ) {
        String resolvedActor = (actor != null && !actor.isBlank()) ? actor.trim() : "system";
        BigDecimal safePrincipal = scaleMoney(principalAmount);
        BigDecimal safeOutstanding = outstandingPrincipal != null ? scaleMoney(outstandingPrincipal) : safePrincipal;
        LoanStatus initialStatus = safeOutstanding.signum() == 0 && loanType != LoanType.OVERDRAFT
                ? LoanStatus.CLOSED
                : LoanStatus.ACTIVE;

        Loan loan = Loan.builder()
                .branchId(branchId)
                .fiscalYearId(fiscalYearId)
                .loanNumber(loanNumber != null ? loanNumber.trim().toUpperCase() : null)
                .lenderType(lenderType)
                .lenderName(lenderName != null ? lenderName.trim() : null)
                .lenderPan(lenderPan != null && !lenderPan.isBlank() ? lenderPan.trim() : null)
                .loanType(loanType)
                .disbursementMode(disbursementMode)
                .ledgerAccountId(ledgerAccountId)
                .linkedPurchaseBillId(linkedPurchaseBillId)
                .principalAmount(safePrincipal)
                .outstandingPrincipal(safeOutstanding)
                .sanctionedLimit(sanctionedLimit != null ? scaleMoney(sanctionedLimit) : null)
                .processingFee(processingFee != null ? scaleMoney(processingFee) : ZERO_MONEY)
                .baseRate(scaleRate(baseRate))
                .premiumRate(scaleRate(premiumRate))
                .annualInterestRate(scaleRate(annualInterestRate))
                .tenureMonths(tenureMonths != null ? tenureMonths : 0)
                .instalmentsPaidOpening(instalmentsPaidOpening != null ? instalmentsPaidOpening : 0)
                .disbursementDate(disbursementDate)
                .firstDueDate(firstDueDate)
                .emiAmount(emiAmount != null ? scaleMoney(emiAmount) : ZERO_MONEY)
                .withholdTdsOnInterest(withholdTdsOnInterest)
                .tdsRate(tdsRate != null ? tdsRate.setScale(2, RoundingMode.HALF_UP) : ZERO_MONEY)
                .currencyCode(currencyCode != null && !currencyCode.isBlank() ? currencyCode.trim().toUpperCase() : "NPR")
                .status(initialStatus)
                .notes(notes != null && !notes.isBlank() ? notes.trim() : null)
                .build();
        loan.assignScope(tenantId, companyId);
        loan.setCreatedBy(resolvedActor);
        loan.setUpdatedBy(resolvedActor);
        return loan;
    }

    public void applyPayment(LoanPaymentType paymentType, BigDecimal principalPaid, BigDecimal interestCapitalized) {
        if (this.status != LoanStatus.ACTIVE) {
            throw new IllegalStateException("Cannot apply payment to closed loan " + this.loanNumber);
        }
        if (paymentType == LoanPaymentType.INTEREST_ADDED) {
            BigDecimal addAmt = scaleMoney(interestCapitalized);
            this.outstandingPrincipal = scaleMoney(this.outstandingPrincipal).add(addAmt).setScale(2, RoundingMode.HALF_UP);
        } else {
            BigDecimal reduceAmt = scaleMoney(principalPaid);
            this.outstandingPrincipal = scaleMoney(this.outstandingPrincipal).subtract(reduceAmt).max(ZERO_MONEY).setScale(2, RoundingMode.HALF_UP);
        }
    }

    public void reversePaymentEffect(LoanPaymentType paymentType, BigDecimal principalPaid, BigDecimal interestCapitalized) {
        if (paymentType == LoanPaymentType.INTEREST_ADDED) {
            BigDecimal subAmt = scaleMoney(interestCapitalized);
            this.outstandingPrincipal = scaleMoney(this.outstandingPrincipal).subtract(subAmt).max(ZERO_MONEY).setScale(2, RoundingMode.HALF_UP);
        } else {
            BigDecimal addAmt = scaleMoney(principalPaid);
            this.outstandingPrincipal = scaleMoney(this.outstandingPrincipal).add(addAmt).setScale(2, RoundingMode.HALF_UP);
            if (this.status == LoanStatus.CLOSED && this.outstandingPrincipal.signum() > 0) {
                this.status = LoanStatus.ACTIVE;
            }
        }
    }

    public void updateInterestRate(BigDecimal newBaseRate, BigDecimal newPremiumRate,
                                   BigDecimal newAnnualRate, BigDecimal newEmiAmount) {
        this.baseRate = scaleRate(newBaseRate);
        this.premiumRate = scaleRate(newPremiumRate);
        this.annualInterestRate = scaleRate(newAnnualRate);
        if (newEmiAmount != null) {
            this.emiAmount = scaleMoney(newEmiAmount);
        }
    }

    public void updateMetadata(String newLenderName, String newLenderPan, BigDecimal newSanctionedLimit,
                               String newNotes, String actor) {
        if (this.status == LoanStatus.CLOSED) {
            throw new IllegalStateException("Cannot edit closed loan " + this.loanNumber);
        }
        if (newLenderName != null) {
            this.lenderName = newLenderName.trim();
        }
        this.lenderPan = (newLenderPan != null && !newLenderPan.isBlank()) ? newLenderPan.trim() : null;
        if (this.loanType == LoanType.OVERDRAFT) {
            this.sanctionedLimit = newSanctionedLimit != null ? scaleMoney(newSanctionedLimit) : null;
        }
        this.notes = (newNotes != null && !newNotes.isBlank()) ? newNotes.trim() : null;
        if (actor != null && !actor.isBlank()) {
            this.setUpdatedBy(actor.trim());
        }
    }

    public void updateFinancialTerms(LocalDate newFirstDueDate, Integer newTenureMonths,
                                     boolean newWithholdTds, BigDecimal newTdsRate, BigDecimal newEmiAmount) {
        if (this.status == LoanStatus.CLOSED) {
            throw new IllegalStateException("Cannot edit closed loan " + this.loanNumber);
        }
        if (newFirstDueDate != null) {
            this.firstDueDate = newFirstDueDate;
        }
        if (newTenureMonths != null) {
            this.tenureMonths = newTenureMonths;
        }
        this.withholdTdsOnInterest = newWithholdTds;
        this.tdsRate = newTdsRate != null ? newTdsRate.setScale(2, RoundingMode.HALF_UP) : ZERO_MONEY;
        if (newEmiAmount != null) {
            this.emiAmount = scaleMoney(newEmiAmount);
        }
    }

    public void close() {
        if (scaleMoney(this.outstandingPrincipal).compareTo(ZERO_MONEY) > 0) {
            throw new IllegalStateException(
                    "Cannot close loan " + this.loanNumber + " with outstanding principal " + this.outstandingPrincipal);
        }
        this.status = LoanStatus.CLOSED;
    }

    private static BigDecimal scaleMoney(BigDecimal val) {
        return (val != null ? val : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal scaleRate(BigDecimal val) {
        return (val != null ? val : BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
    }
}

