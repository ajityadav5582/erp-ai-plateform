import { api } from "./api";

export type PosAnalyticsGranularity =
  | "DAY"
  | "WEEK"
  | "BS_MONTH"
  | "AD_MONTH";

export interface PosAuthorizedSections {
  transactions: boolean;
  sessions: boolean;
  registers: boolean;
  hospitality: boolean;
}

export interface PosTrendMetric {
  currentValue: number;
  previousValue: number;
  deltaPercent: number | null;
}

export interface PosKpiSummary {
  netSales: PosTrendMetric;
  grossSales: PosTrendMetric;
  completedBills: PosTrendMetric;
  averageTicketValue: PosTrendMetric;
  discountAmount: PosTrendMetric;
  vatCollected: PosTrendMetric;
  returnCreditAmount: PosTrendMetric;
  voidedAmount: PosTrendMetric;
  activeOpenSessionsCount: number;
  liveOpenSessionsGrossSales: number;
  voidRatePercent: number;
  returnRatePercent: number;
  discountRatePercent: number;
  cbmsPendingCount: number;
}

export interface SalesTrendBucket {
  key: string;
  label: string;
  periodStart: string;
  periodEnd: string;
  grossSales: number;
  netSales: number;
  returnsAmount: number;
  discountAmount: number;
  vatAmount: number;
  billCount: number;
  avgTicketValue: number;
}

export interface HourlyPeakBucket {
  hourOfDay: number;
  hourLabel: string;
  billCount: number;
  netSales: number;
}

export interface PaymentMethodBreakdownRow {
  paymentMethod: string;
  billCount: number;
  amount: number;
  sharePercent: number;
}

export interface PosTrendAnalyticsResponse {
  from: string;
  to: string;
  previousFrom: string;
  previousTo: string;
  granularity: PosAnalyticsGranularity;
  branchId: number | null;
  companyWide: boolean;
  businessType: string | null;
  chartCurrency: string;
  availableCurrencies: string[];
  authorizedSections: PosAuthorizedSections;
  kpis: PosKpiSummary;
  salesTrendSeries: SalesTrendBucket[];
  hourlyPeakSeries: HourlyPeakBucket[];
  paymentMix: PaymentMethodBreakdownRow[];
}

export interface CbmsPendingException {
  transactionId: number;
  transactionNumber: string | null;
  transactionDate: string;
  completedAt: string | null;
  totalAmount: number;
  retryCount: number;
  cbmsResponse: string | null;
}

export interface CashVarianceException {
  sessionId: number;
  sessionNumber: string;
  registerName: string;
  cashierName: string;
  closedAt: string | null;
  expectedCash: number;
  closingCashAmount: number;
  cashVariance: number;
}

export interface StaleSessionException {
  sessionId: number;
  sessionNumber: string;
  registerName: string;
  cashierName: string;
  openedAt: string;
  openHours: number;
  grossSales: number;
}

export interface VoidReturnException {
  transactionId: number;
  transactionNumber: string | null;
  status: string;
  transactionDate: string;
  cashierName: string;
  reason: string | null;
  totalAmount: number;
}

export interface PosExceptionsResponse {
  branchId: number | null;
  companyWide: boolean;
  businessType: string | null;
  authorizedSections: PosAuthorizedSections;
  cbmsPending: CbmsPendingException[];
  cashVariances: CashVarianceException[];
  staleSessions: StaleSessionException[];
  recentVoidsAndReturns: VoidReturnException[];
}

export interface GetPosTrendsParams {
  from?: string;
  to?: string;
  granularity?: PosAnalyticsGranularity;
  branchId?: number | null;
  companyWide?: boolean;
  currency?: string;
}

export interface GetPosExceptionsParams {
  branchId?: number | null;
  companyWide?: boolean;
  limit?: number;
}

export interface ItemSalesRow {
  itemId: number | null;
  itemCode: string;
  itemName: string;
  uomCode: string;
  unitsSold: number;
  billCount: number;
  grossRevenue: number;
  avgDiscountPercent: number;
  revenueSharePercent: number;
  barcodeRatePercent: number;
}

export interface RegisterPerformanceRow {
  registerId: number;
  registerCode: string;
  registerName: string;
  branchId: number | null;
  warehouseName: string;
  status: string;
  hasOpenSession: boolean;
  billCount: number;
  voidCount: number;
  netSales: number;
  avgTicketValue: number;
  sharePercent: number;
}

export interface CashierScorecardRow {
  cashierId: string;
  cashierName: string;
  completedBills: number;
  voidCount: number;
  voidRatePercent: number;
  grossSales: number;
  discountAmount: number;
  avgTicketValue: number;
  sessionsCount: number;
  netCashVariance: number;
}

export interface BranchComparisonRow {
  branchId: number | null;
  completedBills: number;
  voidCount: number;
  returnCount: number;
  grossSales: number;
  netSales: number;
  avgTicketValue: number;
  sharePercent: number;
}

export interface CreditCustomerRow {
  customerId: number | null;
  customerName: string;
  billCount: number;
  amount: number;
}

export interface TaxAndCreditSummary {
  taxInvoiceCount: number;
  taxInvoiceAmount: number;
  nonTaxBillCount: number;
  nonTaxBillAmount: number;
  creditSalesCount: number;
  creditSalesAmount: number;
  topCreditCustomers: CreditCustomerRow[];
}

export interface OrderChannelRow {
  orderType: string;
  billCount: number;
  salesAmount: number;
  serviceChargeAmount: number;
  deliveryChargeAmount: number;
  sharePercent: number;
}

export interface DeliveryPartnerRow {
  deliveryPartner: string;
  billCount: number;
  salesAmount: number;
}

export interface TableFloorSummary {
  totalTables: number;
  freeTables: number;
  occupiedTables: number;
  orderedTables: number;
  billingTables: number;
  cleaningTables: number;
  totalSeats: number;
  completedTableSessions: number;
  avgDiningMinutes: number | null;
}

export interface KitchenStationRow {
  station: string;
  orderLineCount: number;
  totalQuantity: number;
  modifierRevenue: number;
  activePendingLines: number;
}

export interface WaiterPerformanceRow {
  waiterName: string;
  kotCount: number;
  servedCount: number;
  cancelledCount: number;
}

export interface RoomChargeSummary {
  roomChargeCount: number;
  roomChargeAmount: number;
  distinctRooms: number;
}

export interface HospitalityBreakdown {
  channels: OrderChannelRow[];
  deliveryPartners: DeliveryPartnerRow[];
  tableFloor: TableFloorSummary;
  kitchenStations: KitchenStationRow[];
  waiters: WaiterPerformanceRow[];
  hotelRoomCharges: RoomChargeSummary | null;
}

export interface BasketMetricsSummary {
  totalCompletedBills: number;
  avgLinesPerBill: number;
  avgUnitsPerBill: number;
  singleItemBillCount: number;
  multiItemBillCount: number;
  abandonedParkedCount: number;
  scannedLineCount: number;
  manualOrGridLineCount: number;
  barcodeScanAdoptionPercent: number;
  activeQuickItemTilesCount: number;
}

export interface HighReturnItemRow {
  itemId: number | null;
  itemCode: string;
  itemName: string;
  returnedQuantity: number;
  returnedAmount: number;
  eventCount: number;
}

export interface CounterRetailBreakdown {
  basketMetrics: BasketMetricsSummary;
  highReturnItems: HighReturnItemRow[];
}

export interface PosBreakdownsResponse {
  from: string;
  to: string;
  branchId: number | null;
  companyWide: boolean;
  businessType: string | null;
  chartCurrency: string;
  availableCurrencies: string[];
  authorizedSections: PosAuthorizedSections;
  totalNetSales: number;
  topItems: ItemSalesRow[];
  registers: RegisterPerformanceRow[];
  cashiers: CashierScorecardRow[];
  branches: BranchComparisonRow[];
  taxAndCredit: TaxAndCreditSummary;
  hospitality: HospitalityBreakdown | null;
  counterRetail: CounterRetailBreakdown | null;
}

export interface GetPosBreakdownsParams {
  from?: string;
  to?: string;
  branchId?: number | null;
  companyWide?: boolean;
  currency?: string;
  limit?: number;
}

export interface DayOfWeekSalesRow {
  dayOfWeek: number;
  dayLabel: string;
  billCount: number;
  totalNetSales: number;
  avgDailySales: number;
  indexVsAverage: number;
}

export interface SalesForecastSummary {
  authorized: boolean;
  windowDays: number;
  currentPeriodNetSales: number;
  previousPeriodNetSales: number;
  currentDailyRunRate: number;
  previousDailyRunRate: number;
  runRateDeltaPercent: number | null;
  projectedNext7DaysSales: number;
  projectedNext30DaysSales: number;
  dayOfWeekPattern: DayOfWeekSalesRow[];
}

export interface BranchPosVelocityRow {
  branchId: number | null;
  completedBills: number;
  netSales: number;
  dailyRunRate: number;
  projectedNext30DaysSales: number;
  voidReturnRatePercent: number;
  cbmsPendingCount: number;
}

export interface ShrinkageRiskAlert {
  alertType: string;
  severity: "HIGH" | "MEDIUM" | string;
  title: string;
  description: string;
  referenceId: number | null;
  referenceCode: string | null;
  eventDate: string | null;
  impactAmount: number;
}

export interface StockoutRiskRow {
  itemId: number | null;
  itemCode: string;
  itemName: string;
  uomCode: string;
  warehouseId: number | null;
  warehouseName: string;
  unitsSoldInWindow: number;
  dailyVelocityUnits: number;
  availableStock: number;
  reorderLevel: number;
  daysOfCover: number | null;
  severity: "CRITICAL" | "HIGH" | "MEDIUM" | string;
}

export interface PosIntelligenceResponse {
  from: string;
  to: string;
  previousFrom: string;
  previousTo: string;
  branchId: number | null;
  companyWide: boolean;
  businessType: string | null;
  chartCurrency: string;
  availableCurrencies: string[];
  authorizedSections: PosAuthorizedSections;
  forecast: SalesForecastSummary;
  branchVelocities: BranchPosVelocityRow[];
  shrinkageAlerts: ShrinkageRiskAlert[];
  stockoutRisks: StockoutRiskRow[];
}

export interface GetPosIntelligenceParams {
  from?: string;
  to?: string;
  branchId?: number | null;
  companyWide?: boolean;
  currency?: string;
  limit?: number;
}

const BASE_URL = "/pos/analytics";

export const posAnalyticsApi = api.injectEndpoints({
  endpoints: (build) => ({
    getPosTrends: build.query<PosTrendAnalyticsResponse, GetPosTrendsParams | void>({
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
      providesTags: ["PosTransaction", "PosSession", "PosRegister"],
    }),

    getPosExceptions: build.query<PosExceptionsResponse, GetPosExceptionsParams | void>({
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
      providesTags: ["PosTransaction", "PosSession", "PosRegister"],
    }),

    getPosBreakdowns: build.query<PosBreakdownsResponse, GetPosBreakdownsParams | void>({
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
      providesTags: ["PosTransaction", "PosSession", "PosRegister"],
    }),

    getPosIntelligence: build.query<PosIntelligenceResponse, GetPosIntelligenceParams | void>({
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
      providesTags: ["PosTransaction", "PosSession", "PosRegister"],
    }),
  }),
});

export const {
  useGetPosTrendsQuery,
  useGetPosExceptionsQuery,
  useGetPosBreakdownsQuery,
  useGetPosIntelligenceQuery,
} = posAnalyticsApi;
