package com.erp.business.sales.invoice.domain;

import com.erp.platform.data.entity.BranchScoped;
import com.erp.platform.data.entity.BranchScopeType;
import com.erp.platform.common.constants.IrdBillingConstants;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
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
import jakarta.persistence.Transient;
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
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Sales invoice aggregate root: the IRD tax invoice the company issues to a
 * customer. This is the document the Nepal VAT return is built from.
 *
 * <p><strong>Aggregate boundary.</strong> An invoice owns its lines and nothing
 * else. The sales order, delivery and customer are referenced by id with a frozen
 * snapshot of their display fields, so a later rename never rewrites an issued
 * invoice - an issued tax invoice is a legal record and must be immutable in what
 * it says.
 *
 * <p><strong>IRD mandatory content.</strong> The buyer's PAN, the issue date in
 * both AD and Bikram Sambat, the sequential invoice number, and the VAT breakdown
 * (taxable / exempt / zero-rated / export, and the VAT amount) are all first-class
 * fields, because a valid Nepal tax invoice must carry them and the sales register
 * aggregates them.
 *
 * <p><strong>Totals are derived, never accepted.</strong> {@link #recalculateTotals()}
 * is the single writer of every money field, called after every line mutation, so
 * the header can never disagree with the lines. {@code balanceAmount} is derived
 * from {@code paidAmount}, which only {@link #recordPayment} writes.
 */
@Entity
@Table(
        name = "sales_invoices",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_sales_invoices_tenant_company_number",
                        columnNames = {"tenant_id", "company_id", "invoice_number"}
                ),
                @UniqueConstraint(
                        name = "uk_sales_invoices_pos_transaction",
                        columnNames = {"pos_transaction_id"}
                )
        },
        indexes = {
                @Index(name = "idx_sales_invoices_tenant_company",
                        columnList = "tenant_id, company_id"),
                @Index(name = "idx_sales_invoices_customer",
                        columnList = "tenant_id, company_id, customer_id, invoice_date"),
                @Index(name = "idx_sales_invoices_order",
                        columnList = "tenant_id, company_id, sales_order_id, invoice_date"),
                @Index(name = "idx_sales_invoices_status",
                        columnList = "tenant_id, company_id, status, invoice_date")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class SalesInvoice extends TenantScopedEntity<Long> implements BranchScoped {

    @Override
    public BranchScopeType branchScopeType() {
        return BranchScopeType.BRANCH_REQUIRED;
    }


    private static final long serialVersionUID = 1L;

    private static final int MONEY_SCALE = 4;
    private static final BigDecimal ABBREVIATED_MAX_GRAND_TOTAL = IrdBillingConstants.ABBREVIATED_MAX_GRAND_TOTAL;

    /**
     * IRD sequential invoice number, allocated by the document counter inside the
     * same transaction as the insert. Unique per tenant and company.
     */
    @NotBlank(message = "Invoice number is required")
    @Column(name = "invoice_number", nullable = false, length = 40)
    private String invoiceNumber;

    @Column(name = "fiscal_year_id")
    private Long fiscalYearId;

    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "sales_order_id")
    private Long salesOrderId;

    @Column(name = "pos_transaction_id")
    private Long posTransactionId;

    public void setPosTransactionId(Long posTransactionId) {
        this.posTransactionId = posTransactionId;
    }

    @Column(name = "so_number", length = 40)
    private String soNumber;

    /** The delivery this invoice bills, when raised from one. Optional. */
    @Column(name = "delivery_id")
    private Long deliveryId;

    @Column(name = "delivery_number", length = 40)
    private String deliveryNumber;

    @Column(name = "customer_id")
    private Long customerId;

    @Column(name = "customer_code", nullable = false, length = 64)
    private String customerCode;

    @Column(name = "customer_name", nullable = false, length = 255)
    private String customerName;

    /** Frozen buyer PAN, so a B2B tax invoice carries the buyer's IRD PAN. */
    @Column(name = "customer_pan_number", length = 16)
    private String customerPanNumber;

    @NotNull(message = "Invoice date is required")
    @Column(name = "invoice_date", nullable = false)
    private LocalDate invoiceDate;

    /** Bikram Sambat rendering of {@link #invoiceDate}, derived at creation. */
    @Column(name = "invoice_date_np", nullable = false, length = 20)
    private String invoiceDateNp;

    @Column(name = "transaction_date")
    private LocalDate transactionDate;

    @Column(name = "transaction_date_np", length = 10)
    private String transactionDateNp;

    @Column(name = "due_date")
    private LocalDate dueDate;

    /**
     * Whether this is a full "Tax Invoice". True for a B2B supply (VAT-registered
     * buyer), which must print the buyer's PAN; a simplified invoice to a consumer
     * sets this false.
     */
    @NotNull(message = "Tax invoice flag is required")
    @Column(name = "is_tax_invoice", nullable = false)
    @Builder.Default
    private Boolean isTaxInvoice = true;

    @NotNull(message = "Invoice type is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "invoice_type", nullable = false, length = 32)
    @Builder.Default
    private SalesInvoiceType invoiceType = SalesInvoiceType.TAX_INVOICE;

    @NotBlank(message = "Currency is required")
    @Column(name = "currency", nullable = false, length = 3)
    @Builder.Default
    private String currency = "NPR";

    @NotNull(message = "Status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private SalesInvoiceStatus status = SalesInvoiceStatus.DRAFT;

    // ---- Derived totals. Written only by recalculateTotals(). ----
    /** Net of all lines (VAT-exclusive and excise-exclusive). */
    @Column(name = "subtotal_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal subtotalAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    /** Total self-release excise duty across all non-export lines (computed before discount). */
    @Column(name = "excise_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal exciseAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    /** Net of standard-rated (TAXABLE) lines. The VAT-201 "taxable sales" figure. */
    @Column(name = "taxable_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal taxableAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    /** Net of EXEMPT lines. */
    @Column(name = "exempt_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal exemptAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    /** Net of ZERO_RATED and EXPORT lines. */
    @Column(name = "zero_rated_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal zeroRatedAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    /** Output VAT: the sum of the lines' VAT. The VAT-201 "output tax" figure. */
    @Column(name = "vat_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal vatAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal totalAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    /** Cumulative settled amount. Written only by recordPayment. */
    @Column(name = "paid_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal paidAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    /** What is still owed: total minus paid. Derived. */
    @Column(name = "balance_amount", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal balanceAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "payment_method", length = 40)
    private String paymentMethod;

    // ---- Workflow stamps: NULL until the transition happens. ----
    @Column(name = "issued_at")
    private Instant issuedAt;

    @Column(name = "issued_by", length = 100)
    private String issuedBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by", length = 100)
    private String cancelledBy;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    // ---- IRD CBMS Sync Fields ----
    @Column(name = "cbms_synced", nullable = false, columnDefinition = "boolean default false")
    @Builder.Default
    private Boolean cbmsSynced = false;

    @Column(name = "cbms_sync_time")
    private Instant cbmsSyncTime;

    @Column(name = "cbms_response", length = 500)
    private String cbmsResponse;

    @Column(name = "cbms_retry_count", nullable = false, columnDefinition = "integer default 0")
    @Builder.Default
    private Integer cbmsRetryCount = 0;

    // ---- IRD Print / Reprint Tracking ----
    @Column(name = "print_count", nullable = false, columnDefinition = "integer default 0")
    @Builder.Default
    private Integer printCount = 0;

    @Column(name = "first_printed_at")
    private Instant firstPrintedAt;

    @Column(name = "printed_by", length = 100)
    private String printedBy;

    @Column(name = "last_printed_at")
    private Instant lastPrintedAt;

    @Column(name = "last_printed_by", length = 100)
    private String lastPrintedBy;

    @Column(name = "print_paper_size", length = 16)
    private String printPaperSize;

    @OneToMany(mappedBy = "salesInvoice", cascade = CascadeType.ALL, orphanRemoval = true,
            fetch = FetchType.LAZY)
    @OrderBy("lineNumber ASC")
    @ToString.Exclude
    @Builder.Default
    private List<SalesInvoiceLine> lines = new ArrayList<>();

    // Transient POS billing adjustments (pos_transactions carries these; sales_invoices
    // schema stores only the derived subtotal/taxable/exempt/zeroRated/vat/total totals).
    @Transient
    @Builder.Default
    private BigDecimal posDiscountAmount = BigDecimal.ZERO;

    @Transient
    @Builder.Default
    private BigDecimal posServiceChargeAmount = BigDecimal.ZERO;

    @Transient
    @Builder.Default
    private BigDecimal posDeliveryCharge = BigDecimal.ZERO;

    @Transient
    @Builder.Default
    private boolean posVatApplicable = true;

    // -----------------------------------------------------------------------
    // Construction
    // -----------------------------------------------------------------------

    /**
     * Creates a draft invoice. The Bikram Sambat date is derived from the AD date
     * here, so the two can never drift apart.
     */
    public static SalesInvoice draft(String invoiceNumber, Long salesOrderId, String soNumber,
                                     Long deliveryId, String deliveryNumber,
                                     Long customerId, String customerCode, String customerName,
                                     String customerPanNumber, LocalDate invoiceDate, LocalDate dueDate,
                                     boolean isTaxInvoice, String currency, Long fiscalYearId,
                                     Long branchId, String notes) {
        return draft(invoiceNumber, salesOrderId, soNumber, deliveryId, deliveryNumber,
                customerId, customerCode, customerName, customerPanNumber, invoiceDate, dueDate,
                isTaxInvoice, SalesInvoiceType.TAX_INVOICE, currency, fiscalYearId, branchId, notes);
    }

    public static SalesInvoice draft(String invoiceNumber, Long salesOrderId, String soNumber,
                                     Long deliveryId, String deliveryNumber,
                                     Long customerId, String customerCode, String customerName,
                                     String customerPanNumber, LocalDate invoiceDate, LocalDate dueDate,
                                     boolean isTaxInvoice, SalesInvoiceType invoiceType,
                                     String currency, Long fiscalYearId,
                                     Long branchId, String notes) {
        return draft(invoiceNumber, salesOrderId, soNumber, deliveryId, deliveryNumber,
                customerId, customerCode, customerName, customerPanNumber,
                invoiceDate, null, dueDate, isTaxInvoice, invoiceType, currency,
                fiscalYearId, branchId, notes);
    }

    public static SalesInvoice draft(String invoiceNumber, Long salesOrderId, String soNumber,
                                     Long deliveryId, String deliveryNumber,
                                     Long customerId, String customerCode, String customerName,
                                     String customerPanNumber, LocalDate invoiceDate, LocalDate transactionDate,
                                     LocalDate dueDate, boolean isTaxInvoice, SalesInvoiceType invoiceType,
                                     String currency, Long fiscalYearId,
                                     Long branchId, String notes) {
        Objects.requireNonNull(invoiceDate, "Invoice date is required");
        SalesInvoiceType resolvedType = invoiceType != null ? invoiceType : SalesInvoiceType.TAX_INVOICE;
        LocalDate effectiveTxDate = transactionDate != null ? transactionDate : invoiceDate;
        String effectiveTxDateNp = NepaliDateConverter.format(effectiveTxDate);

        SalesInvoice invoice = SalesInvoice.builder()
                .invoiceNumber(invoiceNumber)
                .salesOrderId(salesOrderId)
                .soNumber(soNumber)
                .deliveryId(deliveryId)
                .deliveryNumber(deliveryNumber)
                .customerId(customerId)
                .customerCode(customerCode)
                .customerName(customerName)
                .customerPanNumber(customerPanNumber)
                .invoiceDate(invoiceDate)
                .invoiceDateNp(NepaliDateConverter.format(invoiceDate))
                .transactionDate(effectiveTxDate)
                .transactionDateNp(effectiveTxDateNp)
                .dueDate(dueDate)
                .isTaxInvoice(resolvedType == SalesInvoiceType.ABBREVIATED_TAX_INVOICE ? Boolean.FALSE : isTaxInvoice)
                .invoiceType(resolvedType)
                .currency(currency != null && !currency.isBlank() ? currency.trim().toUpperCase() : "NPR")
                .fiscalYearId(fiscalYearId)
                .branchId(branchId)
                .notes(notes)
                .status(SalesInvoiceStatus.DRAFT)
                .lines(new ArrayList<>())
                .build();
        invoice.recalculateTotals();
        return invoice;
    }

    // -----------------------------------------------------------------------
    // Line mutation (draft only)
    // -----------------------------------------------------------------------

    public void addLine(SalesInvoiceLine line) {
        requireDraft("add a line to");
        if (lines.stream().anyMatch(existing -> existing.getLineNumber().equals(line.getLineNumber()))) {
            throw new IllegalStateException(
                    "Line number " + line.getLineNumber() + " is already used on this invoice");
        }
        line.assignScope(getTenantId(), getCompanyId());
        line.attachTo(this);
        lines.add(line);
        recalculateTotals();
    }

    public void removeLine(int lineNumber) {
        requireDraft("remove a line from");
        boolean removed = lines.removeIf(existing -> existing.getLineNumber() == lineNumber);
        if (!removed) {
            throw new IllegalStateException("No line " + lineNumber + " on this invoice");
        }
        recalculateTotals();
    }

    // -----------------------------------------------------------------------
    // Totals
    // -----------------------------------------------------------------------

    /**
     * Applies POS-originated hospitality/delivery adjustments (header discount,
     * service charge, and delivery charge) using the exact same rules as
     * {@code PosTransaction.recalculateTotals()} so the materialized invoice
     * matches the POS transaction and GL voucher to the paisa.
     */
    public void applyPosAdjustments(BigDecimal discountAmount,
                                    BigDecimal serviceChargeAmount,
                                    BigDecimal deliveryCharge,
                                    boolean vatApplicable) {
        requireDraft("apply POS adjustments on");
        this.posDiscountAmount = (discountAmount != null && discountAmount.compareTo(BigDecimal.ZERO) > 0)
                ? discountAmount.setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        this.posServiceChargeAmount = (serviceChargeAmount != null && serviceChargeAmount.compareTo(BigDecimal.ZERO) > 0)
                ? serviceChargeAmount.setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        this.posDeliveryCharge = (deliveryCharge != null && deliveryCharge.compareTo(BigDecimal.ZERO) > 0)
                ? deliveryCharge.setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        this.posVatApplicable = vatApplicable;
        recalculateTotals();
    }

    /**
     * Recomputes every derived money field from the lines, including the VAT
     * register breakdown, then re-derives the balance. The single writer.
     */
    public void recalculateTotals() {
        BigDecimal net = BigDecimal.ZERO;
        BigDecimal excise = BigDecimal.ZERO;
        BigDecimal taxable = BigDecimal.ZERO;
        BigDecimal exempt = BigDecimal.ZERO;
        BigDecimal zeroRated = BigDecimal.ZERO;
        BigDecimal vat = BigDecimal.ZERO;
        for (SalesInvoiceLine line : lines) {
            BigDecimal lineNet = line.getLineAmount() != null ? line.getLineAmount() : BigDecimal.ZERO;
            boolean isExportOrZeroRated = line.getVatType() == VatType.EXPORT || line.getVatType() == VatType.ZERO_RATED;
            BigDecimal lineExcise = isExportOrZeroRated
                    ? BigDecimal.ZERO
                    : (line.getExciseAmount() != null ? line.getExciseAmount() : BigDecimal.ZERO);
            BigDecimal lineWithExcise = lineNet.add(lineExcise);
            net = net.add(lineNet);
            excise = excise.add(lineExcise);
            vat = vat.add(line.vatAmount());
            switch (line.getVatType()) {
                case TAXABLE -> taxable = taxable.add(lineWithExcise);
                case EXEMPT -> exempt = exempt.add(lineWithExcise);
                case ZERO_RATED, EXPORT -> zeroRated = zeroRated.add(lineNet);
            }
        }
        this.subtotalAmount = net.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.exciseAmount = excise.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        BigDecimal posDiscount = posDiscountAmount != null ? posDiscountAmount : BigDecimal.ZERO;
        BigDecimal posSc = posServiceChargeAmount != null ? posServiceChargeAmount : BigDecimal.ZERO;
        BigDecimal posDelivery = posDeliveryCharge != null ? posDeliveryCharge : BigDecimal.ZERO;

        if (posDiscount.compareTo(BigDecimal.ZERO) > 0 || posSc.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal netTaxable = taxable;
            BigDecimal netExempt = exempt;
            BigDecimal netZeroRated = zeroRated;

            if (posDiscount.compareTo(BigDecimal.ZERO) > 0 && net.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal taxableDisc = posDiscount.multiply(taxable).divide(net, MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal zeroRatedDisc = posDiscount.multiply(zeroRated).divide(net, MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal exemptDisc = posDiscount.subtract(taxableDisc).subtract(zeroRatedDisc).max(BigDecimal.ZERO);

                netTaxable = taxable.subtract(taxableDisc).max(BigDecimal.ZERO);
                netExempt = exempt.subtract(exemptDisc).max(BigDecimal.ZERO);
                netZeroRated = zeroRated.subtract(zeroRatedDisc).max(BigDecimal.ZERO);
            }

            if (posVatApplicable) {
                this.taxableAmount = netTaxable.add(posSc).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                this.vatAmount = this.taxableAmount.multiply(new BigDecimal("0.13")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                this.exemptAmount = netExempt.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                this.zeroRatedAmount = netZeroRated.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                this.totalAmount = this.taxableAmount.add(this.vatAmount).add(this.exemptAmount).add(this.zeroRatedAmount)
                        .add(posDelivery).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            } else {
                this.taxableAmount = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                this.vatAmount = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                this.exemptAmount = netTaxable.add(netExempt).add(posSc).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                this.zeroRatedAmount = netZeroRated.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                this.totalAmount = this.exemptAmount.add(this.zeroRatedAmount)
                        .add(posDelivery).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            }
        } else {
            this.taxableAmount = taxable.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            this.exemptAmount = exempt.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            this.zeroRatedAmount = zeroRated.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            this.vatAmount = vat.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            this.totalAmount = net.add(excise).add(vat).add(posDelivery).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        }

        BigDecimal paid = this.paidAmount != null ? this.paidAmount : BigDecimal.ZERO;
        this.balanceAmount = this.totalAmount.subtract(paid)
                .max(BigDecimal.ZERO).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    // -----------------------------------------------------------------------
    // Lifecycle
    // -----------------------------------------------------------------------

    public static String newDraftNumber() {
        return "DRAFT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    public boolean isDraftNumber() {
        return this.invoiceNumber == null || this.invoiceNumber.isBlank() || this.invoiceNumber.startsWith("DRAFT-");
    }

    public void assignPaymentMethod(String paymentMethod) {
        if (paymentMethod != null && !paymentMethod.isBlank()) {
            String trimmed = paymentMethod.trim().toUpperCase();
            this.paymentMethod = trimmed.length() > 40 ? trimmed.substring(0, 40) : trimmed;
        }
    }

    /** Issues the draft invoice to the customer. Requires at least one line. */
    public void issue(String actor) {
        issue(actor, null);
    }

    /**
     * Transitions a DRAFT invoice to ISSUED, optionally assigning the sequential
     * fiscal invoice number allocated inside the locked issuing transaction.
     */
    public void issue(String actor, String assignedInvoiceNumber) {
        requireDraft("issue");
        if (lines.isEmpty()) {
            throw new IllegalStateException("Cannot issue an invoice with no lines");
        }
        validateAbbreviatedTaxInvoiceRules();
        if (assignedInvoiceNumber != null && !assignedInvoiceNumber.isBlank()) {
            this.invoiceNumber = assignedInvoiceNumber.trim();
        }
        this.status = SalesInvoiceStatus.ISSUED;
        this.issuedAt = Instant.now();
        this.issuedBy = actor != null && actor.length() > 100 ? actor.substring(0, 100) : actor;
    }

    /**
     * Nepal IRD Schedule 6 restriction: an ABBREVIATED_TAX_INVOICE cannot be issued
     * when the grand total exceeds 10,000 NPR or when any line carries excise duty.
     */
    public void validateAbbreviatedTaxInvoiceRules() {
        if (this.invoiceType != SalesInvoiceType.ABBREVIATED_TAX_INVOICE) {
            return;
        }
        boolean hasExciseDuty = this.lines != null && this.lines.stream().anyMatch(SalesInvoiceLine::hasExciseDuty);
        IrdBillingConstants.validateAbbreviatedTaxInvoice(this.totalAmount, hasExciseDuty);
    }

    /**
     * Applies a payment and re-derives the state. Refuses to overpay, so the
     * balance cannot go negative and a receivable cannot quietly become a credit.
     */
    public void recordPayment(BigDecimal amount) {
        if (status == SalesInvoiceStatus.DRAFT || status == SalesInvoiceStatus.CANCELLED) {
            throw new IllegalStateException("Cannot pay an invoice in status " + status);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Payment amount must be greater than zero");
        }
        BigDecimal newPaid = paidAmount.add(amount);
        if (newPaid.compareTo(totalAmount) > 0) {
            throw new IllegalStateException(
                    "Paying " + amount.toPlainString() + " would exceed the balance of "
                            + balanceAmount.toPlainString() + " on invoice " + invoiceNumber);
        }
        this.paidAmount = newPaid.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.balanceAmount = totalAmount.subtract(this.paidAmount).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.status = SalesInvoiceStatus.fromPaidAmount(totalAmount, this.paidAmount);
    }

    /** Backfills a missing or invalid branch identifier before issuing or event publication. */
    public void assignBranchIfMissing(Long branchId) {
        if ((this.branchId == null || this.branchId <= 0) && branchId != null && branchId > 0) {
            this.branchId = branchId;
        }
    }

    /**
     * Records a credit note (Sales Return) against this invoice, reducing the balance amount.
     */
    public void recordCreditNote(BigDecimal amount) {
        if (status == SalesInvoiceStatus.DRAFT || status == SalesInvoiceStatus.CANCELLED) {
            throw new IllegalStateException("Cannot apply a credit note to an invoice in status " + status);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Credit note amount must be greater than zero");
        }
        BigDecimal deduction = amount.min(this.balanceAmount);
        this.balanceAmount = this.balanceAmount.subtract(deduction).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        if (this.balanceAmount.signum() == 0) {
            this.status = SalesInvoiceStatus.PAID;
        } else if (this.balanceAmount.compareTo(this.totalAmount) < 0) {
            this.status = SalesInvoiceStatus.PARTIALLY_PAID;
        }
    }

    /**
     * Reverses a credit note on Sales Return cancellation.
     */
    public void reverseCreditNote(BigDecimal amount) {
        if (status == SalesInvoiceStatus.DRAFT || status == SalesInvoiceStatus.CANCELLED) {
            throw new IllegalStateException("Cannot reverse a credit note on an invoice in status " + status);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Credit note amount must be greater than zero");
        }
        BigDecimal maxRestorable = this.totalAmount.subtract(this.paidAmount).subtract(this.balanceAmount);
        BigDecimal restoration = amount.min(maxRestorable);
        this.balanceAmount = this.balanceAmount.add(restoration).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        if (this.balanceAmount.compareTo(this.totalAmount.subtract(this.paidAmount)) >= 0) {
            this.status = this.paidAmount.signum() > 0 ? SalesInvoiceStatus.PARTIALLY_PAID : SalesInvoiceStatus.ISSUED;
        }
    }

    /**
     * Reverses a previously applied payment (a cancelled customer receipt) and
     * re-derives the state. Refused if it would take the paid amount below zero.
     */
    public void reversePayment(BigDecimal amount) {
        if (status == SalesInvoiceStatus.DRAFT || status == SalesInvoiceStatus.CANCELLED) {
            throw new IllegalStateException("Cannot reverse a payment on an invoice in status " + status);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Reversed amount must be greater than zero");
        }
        BigDecimal newPaid = paidAmount.subtract(amount);
        if (newPaid.signum() < 0) {
            throw new IllegalStateException(
                    "Reversing " + amount.toPlainString() + " would take invoice " + invoiceNumber
                            + " below zero paid");
        }
        this.paidAmount = newPaid.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.balanceAmount = totalAmount.subtract(this.paidAmount).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.status = SalesInvoiceStatus.fromPaidAmount(totalAmount, this.paidAmount);
    }

    /** Voids the invoice. Refused once any payment has been applied. */
    public void cancel(String actor, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required to cancel an invoice");
        }
        if (status == SalesInvoiceStatus.CANCELLED) {
            throw new IllegalStateException("Invoice " + invoiceNumber + " is already cancelled");
        }
        if (paidAmount.signum() > 0) {
            throw new IllegalStateException(
                    "Invoice " + invoiceNumber + " cannot be cancelled because "
                            + paidAmount.toPlainString() + " has already been paid against it");
        }
        // Zero the balance so cancelled invoices never leave an open receivable
        // in customer aging / statements under Nepal IRD rules.
        this.balanceAmount = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.status = SalesInvoiceStatus.CANCELLED;
        this.cancelledAt = Instant.now();
        this.cancelledBy = actor;
        this.cancellationReason = reason;
    }

    public void markCbmsSynced(String response) {
        markCbmsSynced(Instant.now(), response);
    }

    public void markCbmsSynced(Instant syncTime, String response) {
        this.cbmsSynced = true;
        this.cbmsSyncTime = syncTime != null ? syncTime : Instant.now();
        this.cbmsRetryCount = 0;
        if (response != null) {
            this.cbmsResponse = response.length() > 500 ? response.substring(0, 500) : response;
        }
    }

    public void recordCbmsSyncFailure(String error) {
        this.cbmsSynced = false;
        this.cbmsRetryCount = (this.cbmsRetryCount != null ? this.cbmsRetryCount : 0) + 1;
        if (error != null) {
            this.cbmsResponse = error.length() > 500 ? error.substring(0, 500) : error;
        }
    }

    /**
     * Records an official print or reprint of this sales invoice.
     * First print sets {@code printCount = 1}, {@code firstPrintedAt}, and {@code printedBy};
     * subsequent prints increment {@code printCount} for "Copy of Original - N" tracking.
     */
    public int recordPrint(String actor) {
        return recordPrint(null, actor, Instant.now());
    }

    public int recordPrint(String paperSize, String actor, Instant printedAt) {
        if (this.status == SalesInvoiceStatus.DRAFT || this.status == SalesInvoiceStatus.CANCELLED) {
            throw new IllegalStateException(
                    "Cannot print invoice " + this.invoiceNumber + " in status " + this.status
                            + ". Only issued invoices may be officially printed.");
        }
        int nextCount = (this.printCount == null || this.printCount < 0 ? 0 : this.printCount) + 1;
        Instant now = printedAt != null ? printedAt : Instant.now();
        String normalizedActor = actor != null && actor.length() > 100 ? actor.substring(0, 100) : actor;
        if (nextCount == 1) {
            if (this.firstPrintedAt == null) {
                this.firstPrintedAt = now;
            }
            if (this.printedBy == null || this.printedBy.isBlank()) {
                this.printedBy = normalizedActor;
            }
            if (this.printPaperSize == null || this.printPaperSize.isBlank()) {
                this.printPaperSize = normalizePrintPaperSize(paperSize);
            }
        } else if (this.printPaperSize == null || this.printPaperSize.isBlank()) {
            // Legacy pre-V110 printed invoices acquire a locked paper format cleanly on first reprint.
            this.printPaperSize = normalizePrintPaperSize(paperSize);
        }
        this.printCount = nextCount;
        this.lastPrintedAt = now;
        this.lastPrintedBy = normalizedActor;
        return nextCount;
    }

    private static String normalizePrintPaperSize(String paperSize) {
        if (paperSize == null || paperSize.isBlank()) {
            return "A4";
        }
        return switch (paperSize.trim().toUpperCase(Locale.ROOT)) {
            case "A4", "A5", "THERMAL_80MM" -> paperSize.trim().toUpperCase(Locale.ROOT);
            default -> throw new IllegalArgumentException(
                    "Unsupported print paper size '" + paperSize + "'. Allowed values: A4, A5, THERMAL_80MM.");
        };
    }

    private void requireDraft(String action) {
        if (status != SalesInvoiceStatus.DRAFT) {
            throw new IllegalStateException("Cannot " + action + " an invoice in status " + status);
        }
    }
}
