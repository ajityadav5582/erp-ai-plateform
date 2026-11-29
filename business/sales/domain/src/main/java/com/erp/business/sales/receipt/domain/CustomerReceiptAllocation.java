package com.erp.business.sales.receipt.domain;

import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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

/**
 * A line-level allocation of a {@link CustomerReceipt} against a single sales invoice.
 *
 * <p>A single customer payment (cheque, bank transfer, cash, QR) may settle several invoices;
 * each allocation records the exact amount applied to one specific invoice.
 */
@Entity
@Table(
        name = "customer_receipt_allocations",
        indexes = {
                @Index(name = "idx_cra_tenant_company_receipt",
                        columnList = "tenant_id, company_id, receipt_id"),
                @Index(name = "idx_cra_tenant_company_invoice",
                        columnList = "tenant_id, company_id, sales_invoice_id")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true, exclude = "receipt")
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class CustomerReceiptAllocation extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;
    private static final int MONEY_SCALE = 4;

    @Setter
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "receipt_id", nullable = false)
    private CustomerReceipt receipt;

    @NotNull(message = "Sales invoice ID is required")
    @Column(name = "sales_invoice_id", nullable = false)
    private Long salesInvoiceId;

    @NotBlank(message = "Invoice number is required")
    @Column(name = "invoice_number", nullable = false, length = 60)
    private String invoiceNumber;

    @NotNull(message = "Allocated amount is required")
    @Column(name = "allocated_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal allocatedAmount;

    @Builder.Default
    @Column(name = "discount_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal discountAmount = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    public static CustomerReceiptAllocation of(Long salesInvoiceId,
                                               String invoiceNumber,
                                               BigDecimal allocatedAmount,
                                               BigDecimal discountAmount,
                                               String notes) {
        BigDecimal alloc = allocatedAmount != null
                ? allocatedAmount.setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal disc = discountAmount != null
                ? discountAmount.setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        return CustomerReceiptAllocation.builder()
                .salesInvoiceId(salesInvoiceId)
                .invoiceNumber(invoiceNumber)
                .allocatedAmount(alloc)
                .discountAmount(disc)
                .notes(notes)
                .build();
    }
}

