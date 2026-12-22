import { api } from "./api";

export type FuelDipStatus = "DRAFT" | "POSTED";
export type FuelShiftName = "MORNING" | "EVENING" | "NIGHT";
export type FuelShiftStatus = "OPEN" | "CLOSED" | "POSTED";

export interface FuelTankResponse {
  id: number;
  branchId: number;
  branchName: string | null;
  code: string;
  name: string;
  fuelItemId: number;
  fuelItemName: string | null;
  fuelItemSku: string | null;
  uomCode: string | null;
  warehouseId: number;
  warehouseName: string | null;
  capacityLiters: number;
  currentBookLiters: number;
  liveStockLiters: number;
  lastDipMm: number | null;
  lastDipLiters: number | null;
  lastDipAt: string | null;
  isActive: boolean;
}

export interface SaveFuelTankRequest {
  branchId?: number | null;
  code: string;
  name: string;
  fuelItemId: number;
  warehouseId: number;
  capacityLiters: number;
  isActive?: boolean;
}

export interface FuelNozzleResponse {
  id: number;
  branchId: number;
  branchName: string | null;
  code: string;
  name: string;
  dispenserName: string | null;
  tankId: number;
  tankCode: string | null;
  tankName: string | null;
  fuelItemId: number;
  fuelItemName: string | null;
  fuelItemSku: string | null;
  currentMeterReading: number;
  unitPrice: number;
  isActive: boolean;
}

export interface SaveFuelNozzleRequest {
  branchId?: number | null;
  code: string;
  name: string;
  dispenserName?: string;
  tankId: number;
  fuelItemId?: number | null;
  currentMeterReading: number;
  unitPrice: number;
  isActive?: boolean;
}

export interface FuelTankDipResponse {
  id: number;
  branchId: number;
  branchName: string | null;
  tankId: number;
  tankCode: string | null;
  tankName: string | null;
  fuelItemId: number | null;
  fuelItemName: string | null;
  dipDate: string;
  dipMm: number;
  physicalLiters: number;
  bookLiters: number;
  varianceLiters: number;
  waterLevelMm: number | null;
  temperatureC: number | null;
  notes: string | null;
  status: FuelDipStatus;
  stockAdjustmentId: number | null;
  createdAt: string;
}

export interface RecordFuelTankDipRequest {
  tankId: number;
  dipDate?: string;
  dipMm: number;
  physicalLiters: number;
  waterLevelMm?: number | null;
  temperatureC?: number | null;
  notes?: string;
  postAdjustment?: boolean;
}

export interface FuelNozzleReadingResponse {
  id: number;
  nozzleId: number;
  nozzleCode: string | null;
  nozzleName: string | null;
  dispenserName: string | null;
  tankId: number | null;
  tankCode: string | null;
  fuelItemId: number | null;
  fuelItemName: string | null;
  openingMeter: number;
  closingMeter: number | null;
  grossLiters: number;
  testingLiters: number;
  netBillableLiters: number;
  unitPrice: number;
  salesAmount: number;
}

export interface FuelCreditSlipResponse {
  id: number;
  shiftId: number;
  slipNo: string;
  customerId: number;
  vehicleNo: string;
  driverName: string | null;
  fuelItemId: number;
  fuelItemName: string | null;
  liters: number;
  unitPrice: number;
  amount: number;
  salesInvoiceId: number | null;
  notes: string | null;
}

export interface FuelMeterShiftResponse {
  id: number;
  branchId: number;
  branchName: string | null;
  shiftNumber: string;
  shiftDate: string;
  shiftName: FuelShiftName;
  attendantName: string | null;
  cashierUserId: number | null;
  status: FuelShiftStatus;
  totalGrossLiters: number;
  totalTestingLiters: number;
  totalNetLiters: number;
  totalSalesAmount: number;
  totalCashCollected: number;
  totalDigitalCollected: number;
  totalCreditAmount: number;
  cashShortOver: number;
  notes: string | null;
  closedAt: string | null;
  readings: FuelNozzleReadingResponse[];
  creditSlips: FuelCreditSlipResponse[];
}

export interface FuelDsrRowResponse {
  dateAd: string;
  dateBs: string;
  tankId: number;
  branchId: number;
  branchName: string | null;
  tankCode: string;
  tankName: string;
  fuelItemId: number;
  fuelName: string | null;
  warehouseId: number;
  openingBookStockL: number;
  receiptsL: number;
  netSalesL: number;
  closingBookStockL: number;
  dipMm: number | null;
  physicalDipL: number | null;
  waterLevelMm: number | null;
  varianceL: number | null;
  costRate: number | null;
  varianceAmountNpr: number | null;
}

export interface FuelDsrQueryParams extends FuelScopeParams {
  fromDate?: string;
  toDate?: string;
  tankId?: number | null;
  fiscalYearId?: number | null;
}

export type FuelCreditSlipStatusFilter = "ALL" | "PAID" | "PARTIAL" | "UNPAID";

export interface FuelCreditSlipStatementRow {
  slipId: number;
  dateAd: string;
  dateBs: string;
  branchId: number;
  branchName: string | null;
  shiftNumber: string;
  slipNumber: string;
  customerId: number;
  customerName: string | null;
  customerCode: string | null;
  vehicleNo: string;
  driverName: string | null;
  fuelItemId: number;
  fuelName: string | null;
  liters: number;
  rateNpr: number;
  amountNpr: number;
  invoiceId: number | null;
  invoiceNumber: string | null;
  invoiceStatus: string;
  paidAmountNpr: number;
  balanceDueNpr: number;
}

export interface FuelCreditSlipStatementResponse {
  rows: FuelCreditSlipStatementRow[];
  totalLiters: number;
  totalAmountNpr: number;
  totalPaidNpr: number;
  totalOutstandingNpr: number;
}

export interface FuelSalesMarginRow {
  fuelItemId: number;
  fuelName: string;
  grossDispensedL: number;
  testingL: number;
  netSalesL: number;
  avgSellingRateNpr: number;
  salesRevenueNpr: number;
  avgCostRateNpr: number;
  totalCogsNpr: number;
  grossMarginNpr: number;
  marginPercent: number;
  dipVarianceL: number | null;
  dipVarianceNpr: number | null;
  netAdjustedMarginNpr: number;
}

export interface FuelSalesMarginTotals {
  totalGrossL: number;
  totalTestingL: number;
  totalNetSalesL: number;
  totalRevenueNpr: number;
  totalCogsNpr: number;
  totalGrossMarginNpr: number;
  overallMarginPercent: number;
  totalDipVarianceL: number | null;
  totalDipVarianceNpr: number | null;
  totalNetAdjustedMarginNpr: number;
}

export interface FuelSalesMarginResponse {
  rows: FuelSalesMarginRow[];
  totals: FuelSalesMarginTotals;
}

export interface FuelCreditSlipQueryParams extends FuelScopeParams {
  fromDate?: string;
  toDate?: string;
  customerId?: number | null;
  vehicleNo?: string;
  fuelItemId?: number | null;
  status?: FuelCreditSlipStatusFilter;
  fiscalYearId?: number | null;
}

export interface FuelSalesMarginQueryParams extends FuelScopeParams {
  fromDate?: string;
  toDate?: string;
  fuelItemId?: number | null;
  tankId?: number | null;
  fiscalYearId?: number | null;
}

export type FuelAttendantCashVarianceStatus = "SHORT" | "OVER" | "BALANCED";

export interface FuelAttendantCashVarianceRowResponse {
  shiftId: number;
  shiftNumber: string;
  shiftDateAd: string;
  shiftDateBs: string;
  shiftLabel: string;
  attendantId: number | null;
  attendantName: string | null;
  expectedCash: number;
  actualCashCollected: number;
  digitalAmount: number;
  creditSlipAmount: number;
  cashVariance: number;
  varianceStatus: FuelAttendantCashVarianceStatus;
  status: string;
  notes: string | null;
}

export interface FuelAttendantCashVarianceSummaryResponse {
  attendantId: number | null;
  attendantName: string | null;
  shiftCount: number;
  shortShiftCount: number;
  overShiftCount: number;
  balancedShiftCount: number;
  totalExpectedCash: number;
  totalActualCash: number;
  totalShortAmount: number;
  totalOverAmount: number;
  netVariance: number;
}

export interface FuelAttendantCashVariancePeriodTotalsResponse {
  totalShifts: number;
  totalExpectedCash: number;
  totalActualCash: number;
  totalShortAmount: number;
  totalOverAmount: number;
  netVariance: number;
}

export interface FuelAttendantCashVarianceReportResponse {
  shifts: FuelAttendantCashVarianceRowResponse[];
  summaries: FuelAttendantCashVarianceSummaryResponse[];
  totals: FuelAttendantCashVariancePeriodTotalsResponse;
}

export interface FuelAttendantCashVarianceQueryParams extends FuelScopeParams {
  fromDate?: string;
  toDate?: string;
  attendantId?: number | null;
  fiscalYearId?: number | null;
}

export interface FuelScopeParams {
  branchId?: number | null;
  includeAllBranches?: boolean;
}

export interface OpenFuelShiftRequest {
  branchId?: number | null;
  shiftDate?: string;
  shiftName: FuelShiftName;
  attendantName?: string;
  notes?: string;
}

export interface SaveNozzleReadingRequest {
  nozzleId: number;
  closingMeter: number;
  testingLiters?: number;
  unitPrice?: number;
}

export interface RecordFuelCreditSlipRequest {
  slipNo: string;
  customerId: number;
  vehicleNo: string;
  driverName?: string;
  fuelItemId: number;
  liters: number;
  unitPrice: number;
  amount?: number;
  notes?: string;
}

export interface CloseFuelShiftRequest {
  cashCollected: number;
  digitalCollected: number;
  readings?: SaveNozzleReadingRequest[];
  notes?: string;
}

export const fuelService = api.injectEndpoints({
  endpoints: (builder) => ({
    getFuelTanks: builder.query<FuelTankResponse[], FuelScopeParams | void>({
      query: (params) => ({
        url: "/fuel/tanks",
        method: "GET",
        params: params
          ? {
              ...(params.branchId != null ? { branchId: params.branchId } : {}),
              ...(params.includeAllBranches ? { includeAllBranches: true } : {}),
            }
          : undefined,
      }),
      providesTags: ["FuelTank"],
    }),
    createFuelTank: builder.mutation<FuelTankResponse, SaveFuelTankRequest>({
      query: (body) => ({
        url: "/fuel/tanks",
        method: "POST",
        data: body,
      }),
      invalidatesTags: ["FuelTank"],
    }),
    updateFuelTank: builder.mutation<
      FuelTankResponse,
      { id: number; body: SaveFuelTankRequest }
    >({
      query: ({ id, body }) => ({
        url: `/fuel/tanks/${id}`,
        method: "PUT",
        data: body,
      }),
      invalidatesTags: ["FuelTank"],
    }),

    getFuelTankDips: builder.query<
      FuelTankDipResponse[],
      (FuelScopeParams & { tankId?: number | null }) | void
    >({
      query: (params) => ({
        url: "/fuel/tank-dips",
        method: "GET",
        params: params
          ? {
              ...(params.tankId != null ? { tankId: params.tankId } : {}),
              ...(params.branchId != null ? { branchId: params.branchId } : {}),
              ...(params.includeAllBranches ? { includeAllBranches: true } : {}),
            }
          : undefined,
      }),
      providesTags: ["FuelTankDip"],
    }),
    recordFuelTankDip: builder.mutation<
      FuelTankDipResponse,
      RecordFuelTankDipRequest
    >({
      query: (body) => ({
        url: "/fuel/tank-dips",
        method: "POST",
        data: body,
      }),
      invalidatesTags: ["FuelTankDip", "FuelTank", "StockBalance", "StockAdjustment"],
    }),
    postFuelTankDipAdjustment: builder.mutation<FuelTankDipResponse, number>({
      query: (id) => ({
        url: `/fuel/tank-dips/${id}/post`,
        method: "POST",
      }),
      invalidatesTags: ["FuelTankDip", "FuelTank", "StockBalance", "StockAdjustment"],
    }),

    getFuelNozzles: builder.query<FuelNozzleResponse[], FuelScopeParams | void>({
      query: (params) => ({
        url: "/fuel/nozzles",
        method: "GET",
        params: params
          ? {
              ...(params.branchId != null ? { branchId: params.branchId } : {}),
              ...(params.includeAllBranches ? { includeAllBranches: true } : {}),
            }
          : undefined,
      }),
      providesTags: ["FuelNozzle"],
    }),
    createFuelNozzle: builder.mutation<FuelNozzleResponse, SaveFuelNozzleRequest>({
      query: (body) => ({
        url: "/fuel/nozzles",
        method: "POST",
        data: body,
      }),
      invalidatesTags: ["FuelNozzle"],
    }),
    updateFuelNozzle: builder.mutation<
      FuelNozzleResponse,
      { id: number; body: SaveFuelNozzleRequest }
    >({
      query: ({ id, body }) => ({
        url: `/fuel/nozzles/${id}`,
        method: "PUT",
        data: body,
      }),
      invalidatesTags: ["FuelNozzle", "FuelMeterShift"],
    }),

    getFuelMeterShifts: builder.query<
      FuelMeterShiftResponse[],
      (FuelScopeParams & { status?: FuelShiftStatus }) | void
    >({
      query: (params) => ({
        url: "/fuel/shifts",
        method: "GET",
        params: params
          ? {
              ...(params.branchId != null ? { branchId: params.branchId } : {}),
              ...(params.includeAllBranches ? { includeAllBranches: true } : {}),
              ...(params.status ? { status: params.status } : {}),
            }
          : undefined,
      }),
      providesTags: ["FuelMeterShift"],
    }),
    getFuelMeterShiftById: builder.query<FuelMeterShiftResponse, number>({
      query: (id) => ({
        url: `/fuel/shifts/${id}`,
        method: "GET",
      }),
      providesTags: ["FuelMeterShift"],
    }),
    openFuelMeterShift: builder.mutation<
      FuelMeterShiftResponse,
      OpenFuelShiftRequest
    >({
      query: (body) => ({
        url: "/fuel/shifts",
        method: "POST",
        data: body,
      }),
      invalidatesTags: ["FuelMeterShift"],
    }),
    saveFuelNozzleReadings: builder.mutation<
      FuelMeterShiftResponse,
      { shiftId: number; readings: SaveNozzleReadingRequest[] }
    >({
      query: ({ shiftId, readings }) => ({
        url: `/fuel/shifts/${shiftId}/readings`,
        method: "POST",
        data: { readings },
      }),
      invalidatesTags: ["FuelMeterShift"],
    }),
    addFuelCreditSlip: builder.mutation<
      FuelMeterShiftResponse,
      { shiftId: number; body: RecordFuelCreditSlipRequest }
    >({
      query: ({ shiftId, body }) => ({
        url: `/fuel/shifts/${shiftId}/credit-slips`,
        method: "POST",
        data: body,
      }),
      invalidatesTags: ["FuelMeterShift"],
    }),
    deleteFuelCreditSlip: builder.mutation<
      FuelMeterShiftResponse,
      { shiftId: number; slipId: number }
    >({
      query: ({ shiftId, slipId }) => ({
        url: `/fuel/shifts/${shiftId}/credit-slips/${slipId}`,
        method: "DELETE",
      }),
      invalidatesTags: ["FuelMeterShift"],
    }),
    closeFuelMeterShift: builder.mutation<
      FuelMeterShiftResponse,
      { shiftId: number; body: CloseFuelShiftRequest }
    >({
      query: ({ shiftId, body }) => ({
        url: `/fuel/shifts/${shiftId}/close`,
        method: "POST",
        data: body,
      }),
      invalidatesTags: [
        "FuelMeterShift",
        "FuelNozzle",
        "FuelTank",
        "StockBalance",
        "StockMovement",
        "SalesInvoice",
      ],
    }),
    getFuelDsrReport: builder.query<FuelDsrRowResponse[], FuelDsrQueryParams | void>({
      query: (params) => ({
        url: "/fuel/reports/dsr",
        method: "GET",
        params: params
          ? {
              ...(params.fromDate ? { fromDate: params.fromDate } : {}),
              ...(params.toDate ? { toDate: params.toDate } : {}),
              ...(params.tankId != null ? { tankId: params.tankId } : {}),
              ...(params.fiscalYearId != null ? { fiscalYearId: params.fiscalYearId } : {}),
              ...(params.branchId != null ? { branchId: params.branchId } : {}),
              ...(params.includeAllBranches ? { includeAllBranches: true } : {}),
            }
          : undefined,
      }),
      providesTags: ["FuelTankDip", "FuelTank", "FuelMeterShift", "StockBalance"],
    }),
    getFuelCreditSlipStatement: builder.query<
      FuelCreditSlipStatementResponse,
      FuelCreditSlipQueryParams | void
    >({
      query: (params) => ({
        url: "/fuel/reports/credit-slips",
        method: "GET",
        params: params
          ? {
              ...(params.fromDate ? { fromDate: params.fromDate } : {}),
              ...(params.toDate ? { toDate: params.toDate } : {}),
              ...(params.customerId != null ? { customerId: params.customerId } : {}),
              ...(params.vehicleNo?.trim() ? { vehicleNo: params.vehicleNo.trim() } : {}),
              ...(params.fuelItemId != null ? { fuelItemId: params.fuelItemId } : {}),
              ...(params.status && params.status !== "ALL" ? { status: params.status } : {}),
              ...(params.fiscalYearId != null ? { fiscalYearId: params.fiscalYearId } : {}),
              ...(params.branchId != null ? { branchId: params.branchId } : {}),
              ...(params.includeAllBranches ? { includeAllBranches: true } : {}),
            }
          : undefined,
      }),
      providesTags: ["FuelMeterShift"],
    }),
    getFuelSalesMargin: builder.query<
      FuelSalesMarginResponse,
      FuelSalesMarginQueryParams | void
    >({
      query: (params) => ({
        url: "/fuel/reports/fuel-sales-margin",
        method: "GET",
        params: params
          ? {
              ...(params.fromDate ? { fromDate: params.fromDate } : {}),
              ...(params.toDate ? { toDate: params.toDate } : {}),
              ...(params.fuelItemId != null ? { fuelItemId: params.fuelItemId } : {}),
              ...(params.tankId != null ? { tankId: params.tankId } : {}),
              ...(params.fiscalYearId != null ? { fiscalYearId: params.fiscalYearId } : {}),
              ...(params.branchId != null ? { branchId: params.branchId } : {}),
              ...(params.includeAllBranches ? { includeAllBranches: true } : {}),
            }
          : undefined,
      }),
      providesTags: ["FuelMeterShift", "FuelTankDip", "FuelTank", "StockBalance", "StockMovement"],
    }),
    getFuelAttendantCashVariance: builder.query<
      FuelAttendantCashVarianceReportResponse,
      FuelAttendantCashVarianceQueryParams | void
    >({
      query: (params) => ({
        url: "/fuel/reports/attendant-cash-variance",
        method: "GET",
        params: params
          ? {
              ...(params.fromDate ? { fromDate: params.fromDate } : {}),
              ...(params.toDate ? { toDate: params.toDate } : {}),
              ...(params.attendantId != null ? { attendantId: params.attendantId } : {}),
              ...(params.fiscalYearId != null ? { fiscalYearId: params.fiscalYearId } : {}),
              ...(params.branchId != null ? { branchId: params.branchId } : {}),
              ...(params.includeAllBranches ? { includeAllBranches: true } : {}),
            }
          : undefined,
      }),
      providesTags: ["FuelMeterShift"],
    }),
  }),
});

export const {
  useGetFuelTanksQuery,
  useCreateFuelTankMutation,
  useUpdateFuelTankMutation,
  useGetFuelTankDipsQuery,
  useRecordFuelTankDipMutation,
  usePostFuelTankDipAdjustmentMutation,
  useGetFuelNozzlesQuery,
  useCreateFuelNozzleMutation,
  useUpdateFuelNozzleMutation,
  useGetFuelMeterShiftsQuery,
  useGetFuelMeterShiftByIdQuery,
  useOpenFuelMeterShiftMutation,
  useSaveFuelNozzleReadingsMutation,
  useAddFuelCreditSlipMutation,
  useDeleteFuelCreditSlipMutation,
  useCloseFuelMeterShiftMutation,
  useGetFuelDsrReportQuery,
  useGetFuelCreditSlipStatementQuery,
  useGetFuelSalesMarginQuery,
  useGetFuelAttendantCashVarianceQuery,
} = fuelService;
