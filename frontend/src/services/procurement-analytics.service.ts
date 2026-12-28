import { api } from "./api";
import type { ProcurementCurrencyAmount } from "./procurement-overview.service";

export type AnalyticsGranularity = "WEEK" | "AD_MONTH" | "BS_MONTH";

export interface TrendKpiMetric {
  authorized: boolean;
  currentCount: number;
  previousCount: number;
  currentByCurrency: ProcurementCurrencyAmount[];
  previousByCurrency: ProcurementCurrencyAmount[];
  deltaPercent: number | null;
}

export interface SnapshotPayableKpi {
  authorized: boolean;
  unpaidCount: number;
  overdueCount: number;
  over180Count?: number;
  unpaidByCurrency: ProcurementCurrencyAmount[];
  overdueByCurrency: ProcurementCurrencyAmount[];
  over180ByCurrency?: ProcurementCurrencyAmount[];
  unallocatedAdvanceByCurrency: ProcurementCurrencyAmount[];
}

export interface OpenCommitmentKpi {
  authorized: boolean;
  openOrderCount: number;
  overdueDeliveryCount: number;
  openCommitmentByCurrency: ProcurementCurrencyAmount[];
}

export interface CycleEfficiencyKpi {
  authorized: boolean;
  pendingApprovalCount: number;
  avgApprovalHours: number | null;
  avgPrToPoDays: number | null;
  avgPoToGrnDays: number | null;
  onTimeDeliveryRatePercent: number | null;
}

export interface KpiSummary {
  invoicedSpend: TrendKpiMetric;
  committedPoValue: TrendKpiMetric;
  goodsReceivedValue: TrendKpiMetric;
  paymentsDisbursed: TrendKpiMetric;
  returnsPosted: TrendKpiMetric;
  openCommitments: OpenCommitmentKpi;
  payablesSnapshot: SnapshotPayableKpi;
  cycleEfficiency: CycleEfficiencyKpi;
}

export interface SpendFlowBucket {
  bucketKey: string;
  label: string;
  secondaryLabel: string;
  poCommitted: number;
  grnReceived: number;
  invoicedSpend: number;
  paymentsDisbursed: number;
  returnsPosted: number;
}

export interface LifecycleStage {
  stageKey: string;
  label: string;
  authorized: boolean;
  documentCount: number;
  amountByCurrency: ProcurementCurrencyAmount[];
  conversionRatePercent: number | null;
  avgLeadDays: number | null;
}

export interface AuthorizedSections {
  requisitions: boolean;
  purchaseOrders: boolean;
  goodsReceipts: boolean;
  purchaseInvoices: boolean;
  purchaseReturns: boolean;
  supplierPayments: boolean;
}

export interface ProcurementTrendAnalyticsResponse {
  from: string;
  to: string;
  previousFrom: string;
  previousTo: string;
  granularity: AnalyticsGranularity;
  branchId: number | null;
  companyWide: boolean;
  chartCurrency: string;
  availableCurrencies: string[];
  authorizedSections: AuthorizedSections;
  kpis: KpiSummary;
  spendFlowSeries: SpendFlowBucket[];
  lifecycleFunnel: LifecycleStage[];
}

export interface OverduePoException {
  id: number;
  poNumber: string;
  supplierName: string;
  orderDate: string;
  expectedDeliveryDate: string;
  daysOverdue: number;
  currency: string;
  totalAmount: number;
  outstandingAmount: number;
  status: string;
}

export interface OverdueInvoiceException {
  id: number;
  invoiceNumber: string;
  supplierName: string;
  invoiceDate: string;
  dueDate: string;
  daysOverdue: number;
  currency: string;
  totalAmount: number;
  balanceAmount: number;
  status: string;
}

export interface FailedStockPostException {
  documentType: "GOODS_RECEIPT" | "PURCHASE_RETURN" | string;
  id: number;
  documentNumber: string;
  documentDate: string;
  supplierName: string;
  warehouseName: string | null;
  stockPostStatus: string;
  stockPostError: string | null;
}

export interface AgingApprovalException {
  id: number;
  prNumber: string;
  branchId: number | null;
  priority: string;
  submittedAt: string | null;
  daysWaiting: number;
  currency: string;
  estimatedTotalAmount: number;
}

export interface ProcurementExceptionsResponse {
  branchId: number | null;
  companyWide: boolean;
  authorizedSections: AuthorizedSections;
  overdueDeliveries: OverduePoException[];
  overdueInvoices: OverdueInvoiceException[];
  failedStockPosts: FailedStockPostException[];
  agingApprovals: AgingApprovalException[];
}

export interface SupplierScorecardRow {
  supplierId: number;
  supplierCode: string;
  supplierName: string;
  vatStatus: string;
  panNumber: string;
  orderCount: number;
  invoiceCount: number;
  billedSpend: number;
  spendSharePercent: number;
  onTimeDeliveryPercent: number | null;
  returnedValue: number;
  returnRatePercent: number | null;
  openPayable: number;
}

export interface ItemSpendRow {
  itemId: number;
  itemCode: string;
  itemName: string;
  uomCode: string;
  totalQuantity: number;
  totalSpend: number;
  avgUnitPrice: number;
  invoiceCount: number;
}

export interface WarehouseSpendRow {
  warehouseId: number | null;
  warehouseCode: string;
  warehouseName: string;
  receiptCount: number;
  receivedValue: number;
  landedCostAllocated: number;
  effectiveValue: number;
  sharePercent: number;
}

export interface LandedCostChargeRow {
  chargeType: string;
  chargeCount: number;
  totalAmount: number;
  sharePercent: number;
}

export interface LandedCostSummary {
  authorized: boolean;
  totalBaseGoodsValue: number;
  totalLandedCost: number;
  upliftPercent: number | null;
  charges: LandedCostChargeRow[];
}

export interface ApAgingBucket {
  bucketKey: string;
  label: string;
  invoiceCount: number;
  amount: number;
  sharePercent: number;
}

export interface PaymentMethodRow {
  paymentMethod: string;
  paymentCount: number;
  amount: number;
  sharePercent: number;
}

export interface TaxCategoryRow {
  taxCategory: string;
  lineAmount: number;
  taxableAmount: number;
  taxAmount: number;
}

export interface TaxAndSettlementSummary {
  authorized: boolean;
  tdsWithheldTotal: number;
  receiptBackedInvoiceCount: number;
  receiptBackedInvoiceAmount: number;
  directInvoiceCount: number;
  directInvoiceAmount: number;
  taxCategories: TaxCategoryRow[];
  paymentMethods: PaymentMethodRow[];
}

export interface ThreeWayVarianceRow {
  invoiceId: number;
  invoiceNumber: string;
  invoiceDate: string;
  poNumber: string | null;
  grnNumber: string | null;
  supplierName: string;
  itemCode: string;
  itemName: string;
  uomCode: string;
  currency: string;
  poUnitPrice: number;
  billedUnitPrice: number;
  priceVariancePerUnit: number;
  priceVariancePercent: number | null;
  receivedQuantity: number;
  billedQuantity: number;
  qtyVariance: number;
  monetaryImpact: number;
}

export interface ProcurementBreakdownsResponse {
  from: string;
  to: string;
  branchId: number | null;
  companyWide: boolean;
  chartCurrency: string;
  availableCurrencies: string[];
  authorizedSections: AuthorizedSections;
  totalBilledSpend: number;
  topSuppliers: SupplierScorecardRow[];
  topItems: ItemSpendRow[];
  warehouses: WarehouseSpendRow[];
  landedCost: LandedCostSummary;
  apAging: ApAgingBucket[];
  taxAndSettlement: TaxAndSettlementSummary;
  threeWayVariances: ThreeWayVarianceRow[];
}

export interface GetProcurementTrendsParams {
  from?: string;
  to?: string;
  granularity?: AnalyticsGranularity;
  branchId?: number | null;
  companyWide?: boolean;
  currency?: string;
}

export interface GetProcurementExceptionsParams {
  branchId?: number | null;
  companyWide?: boolean;
  limit?: number;
}

export interface GetProcurementBreakdownsParams {
  from?: string;
  to?: string;
  branchId?: number | null;
  companyWide?: boolean;
  currency?: string;
  limit?: number;
}

export interface ForecastSummary {
  authorized: boolean;
  windowDays: number;
  currentPeriodSpend: number;
  previousPeriodSpend: number;
  currentDailyRunRate: number;
  previousDailyRunRate: number;
  runRateDeltaPercent: number | null;
  projectedNext30DaysSpend: number;
  projectedNext90DaysSpend: number;
  nearTermCashCommitment: number;
}

export interface BranchBurnRateRow {
  branchId: number | null;
  approvedDemandAmount: number;
  orderedAmount: number;
  billedSpendAmount: number;
  dailyRunRate: number;
  projectedNext30DaysSpend: number;
  demandUtilizationPercent: number | null;
}

export interface PriceCreepAlert {
  itemId: number | null;
  itemCode: string;
  itemName: string;
  uomCode: string;
  previousAvgPrice: number;
  currentAvgPrice: number;
  changePercent: number;
  currentQuantity: number;
  estimatedCostImpact: number;
  latestSupplierName: string;
  severity: "HIGH" | "MEDIUM" | string;
}

export interface LeadTimeDriftAlert {
  supplierId: number | null;
  supplierName: string;
  deliveryCount: number;
  previousAvgLeadDays: number | null;
  currentAvgLeadDays: number;
  driftDays: number | null;
  currentOtdPercent: number | null;
  severity: "HIGH" | "MEDIUM" | string;
}

export interface ProcurementInsightAlert {
  alertType: string;
  severity: "HIGH" | "MEDIUM" | string;
  title: string;
  description: string;
  documentId: number | null;
  documentNumber: string | null;
  documentDate: string | null;
  amount: number;
}

export interface ProcurementIntelligenceResponse {
  from: string;
  to: string;
  previousFrom: string;
  previousTo: string;
  branchId: number | null;
  companyWide: boolean;
  chartCurrency: string;
  availableCurrencies: string[];
  authorizedSections: AuthorizedSections;
  forecast: ForecastSummary;
  branchBurnRates: BranchBurnRateRow[];
  priceCreepAlerts: PriceCreepAlert[];
  leadTimeDriftAlerts: LeadTimeDriftAlert[];
  insightAlerts: ProcurementInsightAlert[];
}

export interface GetProcurementIntelligenceParams {
  from?: string;
  to?: string;
  branchId?: number | null;
  companyWide?: boolean;
  currency?: string;
  limit?: number;
}

const BASE_URL = "/procurement/analytics";

export const procurementAnalyticsApi = api.injectEndpoints({
  endpoints: (build) => ({
    getProcurementTrends: build.query<
      ProcurementTrendAnalyticsResponse,
      GetProcurementTrendsParams | void
    >({
      query: (params) => ({
        url: `${BASE_URL}/trends`,
        method: "GET",
        params: params
          ? {
              ...(params.from ? { from: params.from } : {}),
              ...(params.to ? { to: params.to } : {}),
              ...(params.granularity ? { granularity: params.granularity } : {}),
              ...(!params.companyWide && params.branchId != null
                ? { branchId: params.branchId }
                : {}),
              ...(params.companyWide ? { companyWide: true } : {}),
              ...(params.currency ? { currency: params.currency } : {}),
            }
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

    getProcurementExceptions: build.query<
      ProcurementExceptionsResponse,
      GetProcurementExceptionsParams | void
    >({
      query: (params) => ({
        url: `${BASE_URL}/exceptions`,
        method: "GET",
        params: params
          ? {
              ...(!params.companyWide && params.branchId != null
                ? { branchId: params.branchId }
                : {}),
              ...(params.companyWide ? { companyWide: true } : {}),
              ...(params.limit != null ? { limit: params.limit } : {}),
            }
          : undefined,
      }),
      providesTags: [
        "PurchaseRequisition",
        "PurchaseOrder",
        "GoodsReceipt",
        "PurchaseInvoice",
        "PurchaseReturn",
      ],
    }),

    getProcurementBreakdowns: build.query<
      ProcurementBreakdownsResponse,
      GetProcurementBreakdownsParams | void
    >({
      query: (params) => ({
        url: `${BASE_URL}/breakdowns`,
        method: "GET",
        params: params
          ? {
              ...(params.from ? { from: params.from } : {}),
              ...(params.to ? { to: params.to } : {}),
              ...(!params.companyWide && params.branchId != null
                ? { branchId: params.branchId }
                : {}),
              ...(params.companyWide ? { companyWide: true } : {}),
              ...(params.currency ? { currency: params.currency } : {}),
              ...(params.limit != null ? { limit: params.limit } : {}),
            }
          : undefined,
      }),
      providesTags: [
        "PurchaseOrder",
        "GoodsReceipt",
        "PurchaseInvoice",
        "PurchaseReturn",
        "SupplierPayment",
      ],
    }),

    getProcurementIntelligence: build.query<
      ProcurementIntelligenceResponse,
      GetProcurementIntelligenceParams | void
    >({
      query: (params) => ({
        url: `${BASE_URL}/intelligence`,
        method: "GET",
        params: params
          ? {
              ...(params.from ? { from: params.from } : {}),
              ...(params.to ? { to: params.to } : {}),
              ...(!params.companyWide && params.branchId != null
                ? { branchId: params.branchId }
                : {}),
              ...(params.companyWide ? { companyWide: true } : {}),
              ...(params.currency ? { currency: params.currency } : {}),
              ...(params.limit != null ? { limit: params.limit } : {}),
            }
          : undefined,
      }),
      providesTags: [
        "PurchaseRequisition",
        "PurchaseOrder",
        "GoodsReceipt",
        "PurchaseInvoice",
      ],
    }),
  }),
});

export const {
  useGetProcurementTrendsQuery,
  useGetProcurementExceptionsQuery,
  useGetProcurementBreakdownsQuery,
  useGetProcurementIntelligenceQuery,
} = procurementAnalyticsApi;
