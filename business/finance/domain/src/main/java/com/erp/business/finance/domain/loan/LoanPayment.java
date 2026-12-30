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
        name = "loan_payments",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_loan_payments_tenant_company_number",
                        columnNames = {"tenant_id", "company_id", "payment_number"}
                )
        },
        indexes = {
                @Index(name = "idx_loan_payments_scope_date", columnList = "tenant_id, company_id, loan_id, payment_date")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class LoanPayment extends TenantScopedEntity<Long> implements BranchScoped {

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

    @NotNull
    @Column(name = "loan_id", nullable = false)
    private Long loanId;

    @NotBlank
    @Size(max = 40)
    @Column(name = "payment_number", nullable = false, length = 40)
    private String paymentNumber;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_type", nullable = false, length = 30)
    private LoanPaymentType paymentType;

    @NotNull
    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @NotNull
    @Builder.Default
    @Column(name = "principal_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal principalAmount = ZERO_MONEY;

    @NotNull
    @Builder.Default
    @Column(name = "interest_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal interestAmount = ZERO_MONEY;

    @NotNull
    @Builder.Default
    @Column(name = "penal_charges", nullable = false, precision = 19, scale = 2)
    private BigDecimal penalCharges = ZERO_MONEY;

    @NotNull
    @Builder.Default
    @Column(name = "tds_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal tdsAmount = ZERO_MONEY;

    @NotNull
    @Builder.Default
    @Column(name = "net_amount_paid", nullable = false, precision = 19, scale = 2)
    private BigDecimal netAmountPaid = ZERO_MONEY;

    @Column(name = "bank_account_id")
    private Long bankAccountId;

    @Size(max = 100)
    @Column(name = "bank_reference", length = 100)
    private String bankReference;

    @Column(name = "voucher_id")
    private Long voucherId;

    @NotNull
    @Builder.Default
    @Column(name = "tds_deposited", nullable = false)
    private Boolean tdsDeposited = false;

    @NotNull
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private LoanPaymentStatus status = LoanPaymentStatus.POSTED;

    public static LoanPayment create(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            Long loanId,
            String paymentNumber,
            LoanPaymentType paymentType,
            LocalDate paymentDate,
            BigDecimal principalAmount,
            BigDecimal interestAmount,
            BigDecimal penalCharges,
            BigDecimal tdsAmount,
            BigDecimal netAmountPaid,
            Long bankAccountId,
            String bankReference,
            Long voucherId,
            String actor
    ) {
        String resolvedActor = (actor != null && !actor.isBlank()) ? actor.trim() : "system";
        LoanPayment payment = LoanPayment.builder()
                .branchId(branchId)
                .fiscalYearId(fiscalYearId)
                .loanId(loanId)
                .paymentNumber(paymentNumber != null ? paymentNumber.trim().toUpperCase() : null)
                .paymentType(paymentType)
                .paymentDate(paymentDate)
                .principalAmount(scaleMoney(principalAmount))
                .interestAmount(scaleMoney(interestAmount))
                .penalCharges(scaleMoney(penalCharges))
                .tdsAmount(scaleMoney(tdsAmount))
                .netAmountPaid(scaleMoney(netAmountPaid))
                .bankAccountId(bankAccountId)
                .bankReference(bankReference != null && !bankReference.isBlank() ? bankReference.trim() : null)
                .voucherId(voucherId)
                .tdsDeposited(false)
                .status(LoanPaymentStatus.POSTED)
                .build();
        payment.assignScope(tenantId, companyId);
        payment.setCreatedBy(resolvedActor);
        payment.setUpdatedBy(resolvedActor);
        return payment;
    }

    public void cancel() {
        if (this.status == LoanPaymentStatus.CANCELLED) {
            throw new IllegalStateException("Loan payment " + this.paymentNumber + " is already cancelled");
        }
        if (Boolean.TRUE.equals(this.tdsDeposited)) {
            throw new IllegalStateException("Cannot cancel loan payment " + this.paymentNumber + " after TDS is deposited");
        }
        this.status = LoanPaymentStatus.CANCELLED;
    }

    private static BigDecimal scaleMoney(BigDecimal val) {
        return (val != null ? val : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }
}

