import { api } from "./api";

export interface ProcurementCurrencyAmount {
  currency: string;
  amount: number;
}

export interface ProcurementRequisitionSummary {
  authorized: boolean;
  totalCount: number;
  pendingApprovalCount: number;
  approvedReadyForPoCount: number;
  approvedValueByCurrency: ProcurementCurrencyAmount[];
}

export interface ProcurementOrderSummary {
  authorized: boolean;
  totalCount: number;
  activeCount: number;
  awaitingDeliveryCount: number;
  overdueDeliveryCount: number;
  committedValueByCurrency: ProcurementCurrencyAmount[];
}

export interface ProcurementGoodsReceiptSummary {
  authorized: boolean;
  totalCount: number;
  failedOrPendingStockPostCount: number;
  receivedValueByCurrency: ProcurementCurrencyAmount[];
}

export interface ProcurementInvoiceSummary {
  authorized: boolean;
  totalCount: number;
  unpaidCount: number;
  overdueCount: number;
  over180Count?: number;
  unpaidBalanceByCurrency: ProcurementCurrencyAmount[];
  overdueBalanceByCurrency: ProcurementCurrencyAmount[];
  over180BalanceByCurrency?: ProcurementCurrencyAmount[];
}

export interface ProcurementReturnSummary {
  authorized: boolean;
  totalCount: number;
  pendingActionCount: number;
  failedOrPendingStockPostCount: number;
  postedValueByCurrency: ProcurementCurrencyAmount[];
}

export interface ProcurementPaymentSummary {
  authorized: boolean;
  postedCount: number;
  paidValueByCurrency: ProcurementCurrencyAmount[];
  unallocatedAdvanceByCurrency: ProcurementCurrencyAmount[];
}

export interface ProcurementOverviewSummary {
  branchId: number | null;
  companyWide: boolean;
  requisitions: ProcurementRequisitionSummary;
  purchaseOrders: ProcurementOrderSummary;
  goodsReceipts: ProcurementGoodsReceiptSummary;
  purchaseInvoices: ProcurementInvoiceSummary;
  purchaseReturns: ProcurementReturnSummary;
  supplierPayments: ProcurementPaymentSummary;
}

export interface GetProcurementOverviewParams {
  branchId?: number | null;
}

const BASE_URL = "/procurement/overview-summary";

export const procurementOverviewApi = api.injectEndpoints({
  endpoints: (build) => ({
    getProcurementOverviewSummary: build.query<
      ProcurementOverviewSummary,
      GetProcurementOverviewParams | void
    >({
      query: (params) => ({
        url: BASE_URL,
        method: "GET",
        params:
          params && params.branchId != null
            ? { branchId: params.branchId }
            : undefined,
      }),
      providesTags: [
        "PurchaseRequisition",
        "PurchaseOrder",
        "GoodsReceipt",
        "PurchaseInvoice",
        "PurchaseReturn",
        "SupplierPayment",
      ],
    }),
  }),
});

export const { useGetProcurementOverviewSummaryQuery } = procurementOverviewApi;
