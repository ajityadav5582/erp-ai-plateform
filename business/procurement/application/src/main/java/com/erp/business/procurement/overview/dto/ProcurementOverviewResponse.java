package com.erp.business.procurement.overview.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Aggregated procurement overview snapshot for a tenant, company, and branch (or company-wide).
 *
 * <p>All monetary figures are grouped by {@code currency} so multi-currency companies never
 * conflate distinct currencies into a meaningless sum. Each section carries an
 * {@code authorized} flag reflecting the caller's read permissions.
 */
public record ProcurementOverviewResponse(
        Long branchId,
        boolean companyWide,
        RequisitionSummary requisitions,
        PurchaseOrderSummary purchaseOrders,
        GoodsReceiptSummary goodsReceipts,
        PurchaseInvoiceSummary purchaseInvoices,
        PurchaseReturnSummary purchaseReturns,
        SupplierPaymentSummary supplierPayments
) {

    public record CurrencyAmount(
            String currency,
            BigDecimal amount
    ) {}

    public record RequisitionSummary(
            boolean authorized,
            long totalCount,
            long pendingApprovalCount,
            long approvedReadyForPoCount,
            List<CurrencyAmount> approvedValueByCurrency
    ) {
        public static RequisitionSummary unauthorized() {
            return new RequisitionSummary(false, 0, 0, 0, List.of());
        }
    }

    public record PurchaseOrderSummary(
            boolean authorized,
            long totalCount,
            long activeCount,
            long awaitingDeliveryCount,
            long overdueDeliveryCount,
            List<CurrencyAmount> committedValueByCurrency
    ) {
        public static PurchaseOrderSummary unauthorized() {
            return new PurchaseOrderSummary(false, 0, 0, 0, 0, List.of());
        }
    }

    public record GoodsReceiptSummary(
            boolean authorized,
            long totalCount,
            long failedOrPendingStockPostCount,
            List<CurrencyAmount> receivedValueByCurrency
    ) {
        public static GoodsReceiptSummary unauthorized() {
            return new GoodsReceiptSummary(false, 0, 0, List.of());
        }
    }

    public record PurchaseInvoiceSummary(
            boolean authorized,
            long totalCount,
            long unpaidCount,
            long overdueCount,
            long over180Count,
            List<CurrencyAmount> unpaidBalanceByCurrency,
            List<CurrencyAmount> overdueBalanceByCurrency,
            List<CurrencyAmount> over180BalanceByCurrency
    ) {
        public static PurchaseInvoiceSummary unauthorized() {
            return new PurchaseInvoiceSummary(false, 0, 0, 0, 0, List.of(), List.of(), List.of());
        }
    }

    public record PurchaseReturnSummary(
            boolean authorized,
            long totalCount,
            long pendingActionCount,
            long failedOrPendingStockPostCount,
            List<CurrencyAmount> postedValueByCurrency
    ) {
        public static PurchaseReturnSummary unauthorized() {
            return new PurchaseReturnSummary(false, 0, 0, 0, List.of());
        }
    }

    public record SupplierPaymentSummary(
            boolean authorized,
            long postedCount,
            List<CurrencyAmount> paidValueByCurrency,
            List<CurrencyAmount> unallocatedAdvanceByCurrency
    ) {
        public static SupplierPaymentSummary unauthorized() {
            return new SupplierPaymentSummary(false, 0, List.of(), List.of());
        }
    }
}
