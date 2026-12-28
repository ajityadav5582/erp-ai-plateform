package com.erp.business.procurement.purchaseinvoice.domain;

import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.BranchScopeType;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceipt;
import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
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
import lombok.ToString;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * A supplier's invoice for goods the company has received: the payable.
 *
 * <p><strong>This is where the money is owed.</strong> The purchase order is a
 * commitment, the receipt is proof the goods arrived, and this document is the actual
 * claim. It is recorded APPROVED on creation because the supplier has already issued it
 * - see {@link PurchaseInvoiceStatus}.
 *
 * <p><strong>Balance is derived, never accepted.</strong> {@code paidAmount} is
 * incremented only by {@link #recordPayment}, and {@code balanceAmount} is recomputed
 * from it. There is no setter that could make the two disagree, which is what an
 * accounts-payable balance needs: the figure owed is whatever the total says minus
 * whatever has actually been paid.
 *
 * <p><strong>Overpayment is refused.</strong> {@link #recordPayment} will not let a
 * payment take the balance below zero, so the payable cannot quietly become a receivable.
 */
@Entity
@Table(
        name = "purchase_invoices",
        uniqueConstraints = {
                // Scoped by supplier as well as company: the number is the supplier's own,
                // and two suppliers both numbering from one is normal. Keying it on the
                // company alone would reject the second supplier's legitimate INV-0001.
                @UniqueConstraint(
                        name = "uk_purchase_invoices_supplier_number",
                        columnNames = {"tenant_id", "company_id", "supplier_id", "invoice_number"}
                ),
                // One invoice per goods receipt. Without this the same delivery could be
                // billed twice, doubling the payable for one set of goods.
                @UniqueConstraint(
                        name = "uk_purchase_invoices_receipt",
                        columnNames = {"tenant_id", "company_id", "goods_receipt_id"}
                )
        },
        indexes = {
                @Index(name = "idx_purchase_invoices_tenant_company",
                        columnList = "tenant_id, company_id"),
                @Index(name = "idx_purchase_invoices_supplier",
                        columnList = "tenant_id, company_id, supplier_id, invoice_date"),
                @Index(name = "idx_purchase_invoices_order",
                        columnList = "tenant_id, company_id, purchase_order_id, invoice_date"),
                @Index(name = "idx_purchase_invoices_status",
                        columnList = "tenant_id, company_id, status, due_date")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class PurchaseInvoice extends TenantScopedEntity<Long> implements BranchScoped {

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_REQUIRED;
    }


    private static final long serialVersionUID = 1L;

    private static final int MONEY_SCALE = 4;

    @NotBlank(message = "Invoice number is required")
    @Column(name = "invoice_number", nullable = false, length = 60)
    private String invoiceNumber;

    @Column(name = "fiscal_year_id")
    private Long fiscalYearId;

    @Column(name = "branch_id")
    private Long branchId;

    /** The order whose goods are being billed, or null for direct service invoices. */
    @Column(name = "purchase_order_id")
    private Long purchaseOrderId;

    @Column(name = "po_number", length = 40)
    private String poNumber;

    /** The receipt that evidences the delivery, or null for direct service invoices. */
    @Column(name = "goods_receipt_id")
    private Long goodsReceiptId;

    @Column(name = "grn_number", length = 40)
    private String grnNumber;

    @NotNull(message = "Invoice type is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "invoice_type", nullable = false, length = 32)
    @Builder.Default
    private PurchaseInvoiceType invoiceType = PurchaseInvoiceType.GOODS_RECEIPT;

    @NotNull(message = "Invoice date is required")
    @Column(name = "invoice_date", nullable = false)
    private LocalDate invoiceDate;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @NotNull(message = "Supplier is required")
    @Column(name = "supplier_id", nullable = false)
    private Long supplierId;

    @Column(name = "supplier_code", nullable = false, length = 64)
    private String supplierCode;

    @Column(name = "supplier_name", nullable = false, length = 255)
    private String supplierName;

    /** Snapshot of supplier VAT registration status at invoice creation time. */
    @Column(name = "supplier_vat_registration_status", length = 20)
    private String supplierVatRegistrationStatus;

    /** Snapshot of supplier VAT registration number at invoice creation time. */
    @Column(name = "supplier_vat_registration_number", length = 64)
    private String supplierVatRegistrationNumber;

    /** Snapshot of supplier tax ID (PAN) at invoice creation time. */
    @Column(name = "supplier_tax_id", length = 64)
    private String supplierTaxId;

    public void setSupplierVatSnapshot(String status, String vatNumber, String taxId) {
        this.supplierVatRegistrationStatus = status;
        this.supplierVatRegistrationNumber = vatNumber;
        this.supplierTaxId = taxId;
    }

    public void assignFiscalYear(Long fiscalYearId) {
        if (fiscalYearId != null) {
            this.fiscalYearId = fiscalYearId;
        }
    }

    @Column(name = "currency", nullable = false, length = 3)
    @Builder.Default
    private String currency = "NPR";

    @NotNull(message = "Status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private PurchaseInvoiceStatus status = PurchaseInvoiceStatus.APPROVED;

    /** Net of the invoice lines. Derived, never accepted. */
    @Column(name = "subtotal_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal subtotalAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal taxAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal totalAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    @Column(name = "is_tds_applicable", nullable = false)
    @Builder.Default
    private Boolean isTdsApplicable = false;

    @Column(name = "tds_rate", precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal tdsRate = BigDecimal.ZERO;

    @Column(name = "tds_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal tdsAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    @Column(name = "net_payable_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal netPayableAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    /** Cumulative settled amount. Written only by {@link #recordPayment}. */
    @Column(name = "paid_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal paidAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    /** What is still owed: total minus paid. Derived. */
    @Column(name = "balance_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal balanceAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "is_import", nullable = false)
    @Builder.Default
    private Boolean isImport = false;

    @Column(name = "customs_declaration_no", length = 80)
    private String customsDeclarationNo;

    @Column(name = "customs_declaration_date")
    private LocalDate customsDeclarationDate;

    @Column(name = "customs_declaration_date_np", length = 10)
    private String customsDeclarationDateNp;

    public void configureImport(Boolean isImport, String customsDeclarationNo,
                                LocalDate customsDeclarationDate, String customsDeclarationDateNp) {
        if (Boolean.TRUE.equals(isImport)) {
            this.isImport = true;
            this.customsDeclarationNo = (customsDeclarationNo != null && !customsDeclarationNo.isBlank())
                    ? customsDeclarationNo.trim()
                    : null;
            this.customsDeclarationDate = customsDeclarationDate;
            if (customsDeclarationDateNp != null && !customsDeclarationDateNp.isBlank()) {
                this.customsDeclarationDateNp = customsDeclarationDateNp.trim();
            } else if (customsDeclarationDate != null) {
                try {
                    this.customsDeclarationDateNp = com.erp.platform.common.nepali.date.NepaliDateConverter.format(customsDeclarationDate);
                } catch (Exception ignored) {
                    this.customsDeclarationDateNp = null;
                }
            }
        } else {
            this.isImport = false;
            this.customsDeclarationNo = null;
            this.customsDeclarationDate = null;
            this.customsDeclarationDateNp = null;
        }
        recalculateTotals();
    }

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by", length = 100)
    private String cancelledBy;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @OneToMany(mappedBy = "purchaseInvoice", cascade = CascadeType.ALL, orphanRemoval = true,
            fetch = FetchType.LAZY)
    @OrderBy("lineNumber ASC")
    @ToString.Exclude
    @Builder.Default
    private List<PurchaseInvoiceLine> lines = new ArrayList<>();

    /**
     * Creates an approved invoice against a received delivery.
     *
     * <p>Supplier, currency, branch and fiscal year are copied from the receipt. An
     * invoice is a claim about a specific delivery, and the supplier on that delivery is
     * not a choice the accounts clerk makes.
     *
     * @param invoiceNumber the supplier's own invoice number
     * @param invoiceDate   the invoice date, defaults to today when null
     * @param dueDate       when payment falls due, may be null
     * @param receipt       the receipt being billed
     * @param notes         free text notes, may be null
     * @return a new unsaved invoice with no lines
     */
    public static PurchaseInvoice approved(String invoiceNumber, LocalDate invoiceDate,
                                           LocalDate dueDate, GoodsReceipt receipt, String notes) {

        return PurchaseInvoice.builder()
                .invoiceNumber(invoiceNumber)
                .invoiceDate(invoiceDate == null ? LocalDate.now() : invoiceDate)
                .dueDate(dueDate)
                .invoiceType(PurchaseInvoiceType.GOODS_RECEIPT)
                .purchaseOrderId(receipt.getPurchaseOrderId())
                .poNumber(receipt.getPoNumber())
                .goodsReceiptId(receipt.getId())
                .grnNumber(receipt.getGrnNumber())
                .fiscalYearId(receipt.getFiscalYearId())
                .branchId(receipt.getBranchId())
                .supplierId(receipt.getSupplierId())
                .supplierCode(receipt.getSupplierCode())
                .supplierName(receipt.getSupplierName())
                .currency(receipt.getCurrency())
                .status(PurchaseInvoiceStatus.APPROVED)
                .notes(notes)
                .lines(new ArrayList<>())
                .build();
    }

    /**
     * Creates an approved direct invoice (for services, non-physical goods, or direct expenses)
     * without requiring a warehouse Goods Receipt Note.
     */
    public static PurchaseInvoice direct(String invoiceNumber, LocalDate invoiceDate,
                                         LocalDate dueDate, Long supplierId, String supplierCode,
                                         String supplierName, String currency, Long branchId,
                                         Long fiscalYearId, String notes) {

        return PurchaseInvoice.builder()
                .invoiceNumber(invoiceNumber)
                .invoiceDate(invoiceDate == null ? LocalDate.now() : invoiceDate)
                .dueDate(dueDate)
                .invoiceType(PurchaseInvoiceType.DIRECT)
                .purchaseOrderId(null)
                .poNumber(null)
                .goodsReceiptId(null)
                .grnNumber(null)
                .fiscalYearId(fiscalYearId)
                .branchId(branchId)
                .supplierId(supplierId)
                .supplierCode(supplierCode)
                .supplierName(supplierName)
                .currency(currency == null || currency.isBlank() ? "NPR" : currency)
                .status(PurchaseInvoiceStatus.APPROVED)
                .notes(notes)
                .lines(new ArrayList<>())
                .build();
    }

    /**
     * Adds a line and refreshes the header totals.
     *
     * @param line the line to add
     */
    public void addLine(PurchaseInvoiceLine line) {
        if (lines.stream().anyMatch(existing ->
                existing.getLineNumber().equals(line.getLineNumber()))) {
            throw new IllegalStateException(
                    "Line number " + line.getLineNumber() + " is already used on this invoice");
        }
        line.assignScope(getTenantId(), getCompanyId());
        line.attachTo(this);
        lines.add(line);
        recalculateTotals();
    }

    /**
     * Recomputes subtotal, tax and total from the lines, then re-derives the balance.
     *
     * <p>The payable figure accounts payable reports is {@link #balanceAmount}, and it
     * is only ever written here - never supplied by a caller.
     */
    public void configureTds(Boolean isTdsApplicable, BigDecimal tdsRate) {
        if (Boolean.TRUE.equals(isTdsApplicable)) {
            this.isTdsApplicable = true;
            this.tdsRate = tdsRate != null ? tdsRate : new BigDecimal("1.50");
        } else {
            this.isTdsApplicable = false;
            this.tdsRate = BigDecimal.ZERO;
        }
        recalculateTotals();
    }

    public void recalculateTotals() {
        boolean importing = Boolean.TRUE.equals(this.isImport);
        BigDecimal net = BigDecimal.ZERO;
        BigDecimal duty = BigDecimal.ZERO;
        BigDecimal excise = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        for (PurchaseInvoiceLine line : lines) {
            net = net.add(line.getLineAmount());
            excise = excise.add(line.getExciseAmount() != null ? line.getExciseAmount() : BigDecimal.ZERO);
            if (importing) {
                duty = duty.add(line.getCustomsDuty() != null ? line.getCustomsDuty() : BigDecimal.ZERO);
            }
            tax = tax.add(line.effectiveTaxAmount(importing));
        }
        this.subtotalAmount = net.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.taxAmount = tax.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.totalAmount = net.add(duty).add(excise).add(tax).setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        if (Boolean.TRUE.equals(this.isTdsApplicable) && this.tdsRate != null && this.tdsRate.compareTo(BigDecimal.ZERO) > 0) {
            this.tdsAmount = this.subtotalAmount.multiply(this.tdsRate)
                    .divide(new BigDecimal("100"), MONEY_SCALE, RoundingMode.HALF_UP);
        } else {
            this.tdsAmount = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        }

        this.netPayableAmount = this.totalAmount.subtract(this.tdsAmount).max(BigDecimal.ZERO).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.balanceAmount = this.netPayableAmount.subtract(this.paidAmount)
                .max(BigDecimal.ZERO).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Applies a payment to this invoice and re-derives its state.
     *
     * @param amount the amount paid, must be positive
     * @throws IllegalStateException if the invoice is cancelled or the amount would
     *         overpay it
     */
    public void recordPayment(BigDecimal amount) {
        if (status == PurchaseInvoiceStatus.CANCELLED) {
            throw new IllegalStateException(
                    "Cannot pay a cancelled invoice " + invoiceNumber);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Payment amount must be greater than zero");
        }
        BigDecimal effectivePayable = (this.netPayableAmount != null && this.netPayableAmount.signum() > 0)
                ? this.netPayableAmount
                : this.totalAmount;
        if (effectivePayable.signum() <= 0) {
            throw new IllegalStateException("Invoice " + invoiceNumber + " has no amount to pay");
        }

        BigDecimal newPaid = paidAmount.add(amount);
        if (newPaid.compareTo(effectivePayable) > 0) {
            throw new IllegalStateException(
                    "Paying " + amount.toPlainString() + " would exceed the balance of "
                            + balanceAmount.toPlainString() + " on invoice " + invoiceNumber);
        }

        this.paidAmount = newPaid.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.balanceAmount = effectivePayable.subtract(this.paidAmount).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.status = PurchaseInvoiceStatus.fromPaidAmount(effectivePayable, this.paidAmount);
    }

    /** Restores an allocation when a pending cheque is returned unpaid. */
    public void reversePayment(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("Reversal amount must be positive");
        if (amount.compareTo(this.paidAmount) > 0) throw new IllegalStateException("Reversal exceeds amount paid on " + invoiceNumber);
        BigDecimal effectivePayable = (this.netPayableAmount != null && this.netPayableAmount.signum() > 0) ? this.netPayableAmount : this.totalAmount;
        this.paidAmount = this.paidAmount.subtract(amount).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.balanceAmount = effectivePayable.subtract(this.paidAmount).max(BigDecimal.ZERO).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.status = PurchaseInvoiceStatus.fromPaidAmount(effectivePayable, this.paidAmount);
    }

    /**
     * Applies a debit note reduction to this invoice's payable balance.
     *
     * @param amount the debit note total amount
     */
    public void recordDebitNote(BigDecimal amount) {
        if (status == PurchaseInvoiceStatus.CANCELLED) {
            throw new IllegalStateException("Cannot apply a debit note to a cancelled invoice " + invoiceNumber);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Debit note amount must be positive");
        }
        this.balanceAmount = this.balanceAmount.subtract(amount).max(BigDecimal.ZERO).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        if (this.balanceAmount.signum() == 0 && this.status != PurchaseInvoiceStatus.CANCELLED) {
            this.status = PurchaseInvoiceStatus.PAID;
        }
    }

    /**
     * Reverses a previously applied debit note (e.g. if the return was cancelled).
     */
    public void reverseDebitNote(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Debit note reversal amount must be positive");
        }
        BigDecimal effectivePayable = (this.netPayableAmount != null && this.netPayableAmount.signum() > 0)
                ? this.netPayableAmount
                : this.totalAmount;
        BigDecimal maxBalance = effectivePayable.subtract(this.paidAmount).max(BigDecimal.ZERO);
        this.balanceAmount = this.balanceAmount.add(amount).min(maxBalance).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.status = PurchaseInvoiceStatus.fromPaidAmount(effectivePayable, this.paidAmount);
    }

    /**
     * Voids this invoice. A reason is required.
     *
     * <p>Refused once payment has been made: a settled invoice cannot be voided, because
     * undoing it would need a reversing payment that this document no longer represents.
     *
     * @param actor  the acting user id
     * @param reason why the invoice is being voided
     */
    public void cancel(String actor, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required to cancel an invoice");
        }
        if (status == PurchaseInvoiceStatus.CANCELLED) {
            throw new IllegalStateException("Invoice " + invoiceNumber + " is already cancelled");
        }
        if (paidAmount.signum() > 0) {
            throw new IllegalStateException(
                    "Invoice " + invoiceNumber + " cannot be cancelled because "
                            + paidAmount.toPlainString() + " has already been paid against it");
        }
        this.status = PurchaseInvoiceStatus.CANCELLED;
        this.cancelledAt = Instant.now();
        this.cancelledBy = actor;
        this.cancellationReason = reason;
    }
}
