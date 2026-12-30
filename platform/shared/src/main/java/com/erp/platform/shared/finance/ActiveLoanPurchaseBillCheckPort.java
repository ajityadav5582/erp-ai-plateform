package com.erp.platform.shared.finance;

/**
 * Cross-module pre-check preventing cancellation of a {@code PurchaseInvoice}
 * while an {@code ACTIVE} loan references it via {@code linked_purchase_bill_id}.
 */
public interface ActiveLoanPurchaseBillCheckPort {

    boolean hasActiveLoanForPurchaseBill(Long tenantId, Long companyId, Long purchaseBillId);
}
