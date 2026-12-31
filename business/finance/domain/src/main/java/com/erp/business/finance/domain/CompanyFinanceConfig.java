package com.erp.business.finance.domain;

import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Company finance defaults mapping business transactions to Chart of Accounts.
 */
@Entity
@Table(
        name = "company_finance_configs",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_company_finance_config",
                        columnNames = {"tenant_id", "company_id"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class CompanyFinanceConfig extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_cash_account_id")
    private Account defaultCashAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_bank_account_id")
    private Account defaultBankAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_receivable_account_id")
    private Account defaultReceivableAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_customer_advance_account_id")
    private Account defaultCustomerAdvanceAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_payable_account_id")
    private Account defaultPayableAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_sales_account_id")
    private Account defaultSalesAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_cogs_account_id")
    private Account defaultCogsAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_inventory_account_id")
    private Account defaultInventoryAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_vat_output_account_id")
    private Account defaultVatOutputAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_vat_input_account_id")
    private Account defaultVatInputAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_retained_earnings_account_id")
    private Account defaultRetainedEarningsAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_tds_payable_account_id")
    private Account defaultTdsPayableAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_qr_account_id")
    private Account defaultQrAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_card_account_id")
    private Account defaultCardAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_pdc_receivable_account_id")
    private Account defaultPdcReceivableAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_pdc_payable_account_id")
    private Account defaultPdcPayableAccount;

    @Builder.Default
    @Column(name = "auto_post_sales_invoices", nullable = false)
    private Boolean autoPostSalesInvoices = true;

    @Builder.Default
    @Column(name = "auto_post_customer_receipts", nullable = false)
    private Boolean autoPostCustomerReceipts = true;

    @Builder.Default
    @Column(name = "auto_post_supplier_payments", nullable = false)
    private Boolean autoPostSupplierPayments = true;

    @Builder.Default
    @Column(name = "auto_post_pos_sales", nullable = false)
    private Boolean autoPostPosSales = true;

    @Builder.Default
    @Column(name = "auto_post_stock_adjustments", nullable = false)
    private Boolean autoPostStockAdjustments = true;

    @Builder.Default
    @Column(name = "auto_post_purchase_invoices", nullable = false)
    private Boolean autoPostPurchaseInvoices = true;

    public static CompanyFinanceConfig createDefault(Long tenantId, Long companyId) {
        CompanyFinanceConfig config = CompanyFinanceConfig.builder()
                .autoPostSalesInvoices(true)
                .autoPostCustomerReceipts(true)
                .autoPostSupplierPayments(true)
                .autoPostPosSales(true)
                .autoPostStockAdjustments(true)
                .autoPostPurchaseInvoices(true)
                .build();
        config.assignScope(tenantId, companyId);
        return config;
    }

    public void updateAccounts(Account cash, Account bank, Account ar, Account ap,
                               Account sales, Account cogs, Account inventory,
                               Account vatOutput, Account vatInput, Account retainedEarnings) {
        updateAccounts(cash, bank, ar, ap, sales, cogs, inventory, vatOutput, vatInput, retainedEarnings, null);
    }

    public void updateAccounts(Account cash, Account bank, Account ar, Account ap,
                               Account sales, Account cogs, Account inventory,
                               Account vatOutput, Account vatInput, Account retainedEarnings,
                               Account tdsPayable) {
        updateAccounts(cash, bank, ar, ap, sales, cogs, inventory, vatOutput, vatInput, retainedEarnings, tdsPayable, null, null);
    }

    public void updateAccounts(Account cash, Account bank, Account ar, Account ap,
                               Account sales, Account cogs, Account inventory,
                               Account vatOutput, Account vatInput, Account retainedEarnings,
                               Account tdsPayable, Account qr, Account card) {
        if (cash != null) this.defaultCashAccount = cash;
        if (bank != null) this.defaultBankAccount = bank;
        if (ar != null) this.defaultReceivableAccount = ar;
        if (ap != null) this.defaultPayableAccount = ap;
        if (sales != null) this.defaultSalesAccount = sales;
        if (cogs != null) this.defaultCogsAccount = cogs;
        if (inventory != null) this.defaultInventoryAccount = inventory;
        if (vatOutput != null) this.defaultVatOutputAccount = vatOutput;
        if (vatInput != null) this.defaultVatInputAccount = vatInput;
        if (retainedEarnings != null) this.defaultRetainedEarningsAccount = retainedEarnings;
        if (tdsPayable != null) this.defaultTdsPayableAccount = tdsPayable;
        if (qr != null) this.defaultQrAccount = qr;
        if (card != null) this.defaultCardAccount = card;
    }
}

