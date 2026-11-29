package com.erp.business.finance.dto;

public record UpdateFinanceConfigRequest(
        Long defaultCashAccountId,
        Long defaultBankAccountId,
        Long defaultReceivableAccountId,
        Long defaultPayableAccountId,
        Long defaultSalesAccountId,
        Long defaultCogsAccountId,
        Long defaultInventoryAccountId,
        Long defaultVatOutputAccountId,
        Long defaultVatInputAccountId,
        Long defaultRetainedEarningsAccountId,
        Long defaultTdsPayableAccountId,
        Long defaultQrAccountId,
        Long defaultCardAccountId,
        Boolean autoPostSalesInvoices,
        Boolean autoPostCustomerReceipts,
        Boolean autoPostSupplierPayments,
        Boolean autoPostPosSales,
        Boolean autoPostStockAdjustments,
        Boolean autoPostPurchaseInvoices
) {
    public UpdateFinanceConfigRequest(
            Long defaultCashAccountId,
            Long defaultBankAccountId,
            Long defaultReceivableAccountId,
            Long defaultPayableAccountId,
            Long defaultSalesAccountId,
            Long defaultCogsAccountId,
            Long defaultInventoryAccountId,
            Long defaultVatOutputAccountId,
            Long defaultVatInputAccountId,
            Long defaultRetainedEarningsAccountId,
            Long defaultTdsPayableAccountId,
            Boolean autoPostSalesInvoices,
            Boolean autoPostCustomerReceipts,
            Boolean autoPostSupplierPayments,
            Boolean autoPostPosSales,
            Boolean autoPostStockAdjustments,
            Boolean autoPostPurchaseInvoices
    ) {
        this(defaultCashAccountId, defaultBankAccountId, defaultReceivableAccountId, defaultPayableAccountId,
                defaultSalesAccountId, defaultCogsAccountId, defaultInventoryAccountId, defaultVatOutputAccountId,
                defaultVatInputAccountId, defaultRetainedEarningsAccountId, defaultTdsPayableAccountId,
                null, null, autoPostSalesInvoices, autoPostCustomerReceipts, autoPostSupplierPayments,
                autoPostPosSales, autoPostStockAdjustments, autoPostPurchaseInvoices);
    }

    public UpdateFinanceConfigRequest(
            Long defaultCashAccountId,
            Long defaultBankAccountId,
            Long defaultReceivableAccountId,
            Long defaultPayableAccountId,
            Long defaultSalesAccountId,
            Long defaultCogsAccountId,
            Long defaultInventoryAccountId,
            Long defaultVatOutputAccountId,
            Long defaultVatInputAccountId,
            Long defaultRetainedEarningsAccountId,
            Boolean autoPostSalesInvoices,
            Boolean autoPostCustomerReceipts,
            Boolean autoPostSupplierPayments,
            Boolean autoPostPosSales,
            Boolean autoPostStockAdjustments,
            Boolean autoPostPurchaseInvoices
    ) {
        this(defaultCashAccountId, defaultBankAccountId, defaultReceivableAccountId, defaultPayableAccountId,
                defaultSalesAccountId, defaultCogsAccountId, defaultInventoryAccountId, defaultVatOutputAccountId,
                defaultVatInputAccountId, defaultRetainedEarningsAccountId, null,
                null, null, autoPostSalesInvoices, autoPostCustomerReceipts, autoPostSupplierPayments,
                autoPostPosSales, autoPostStockAdjustments, autoPostPurchaseInvoices);
    }
}
