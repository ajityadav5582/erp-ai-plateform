package com.erp.platform.shared.finance;

/**
 * Cross-module pre-check preventing cancellation of a {@code PurchaseInvoice}
 * while an {@code ACTIVE} fixed asset references it via {@code linked_purchase_bill_id}.
 */
public interface ActiveFixedAssetPurchaseBillCheckPort {

    boolean hasActiveAssetForPurchaseBill(Long tenantId, Long companyId, Long purchaseBillId);
}
