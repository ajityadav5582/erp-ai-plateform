import { api } from "./api";
import { downloadBackendExport } from "@/lib/export-utils";

export const DEPRECIATION_POOLS = [
  "BLOCK_A",
  "BLOCK_B",
  "BLOCK_C",
  "BLOCK_D",
  "BLOCK_E",
] as const;
export type DepreciationPool = (typeof DEPRECIATION_POOLS)[number];

export const DEPRECIATION_POOL_LABELS: Record<
  DepreciationPool,
  { short: string; label: string; defaultRate: number }
> = {
  BLOCK_A: { short: "Pool A", label: "Pool A · Buildings & Structures (5%)", defaultRate: 5 },
  BLOCK_B: { short: "Pool B", label: "Pool B · Computers & Office Equipment (25%)", defaultRate: 25 },
  BLOCK_C: { short: "Pool C", label: "Pool C · Vehicles & Automobiles (20%)", defaultRate: 20 },
  BLOCK_D: { short: "Pool D", label: "Pool D · Plant & Machinery (15%)", defaultRate: 15 },
  BLOCK_E: { short: "Pool E", label: "Pool E · Intangible Assets (SLM / Life)", defaultRate: 0 },
};

export const ASSET_PURCHASE_SOURCES = [
  "OPENING_BALANCE",
  "PURCHASE_BILL",
] as const;
export type AssetPurchaseSource = (typeof ASSET_PURCHASE_SOURCES)[number];

export const ASSET_PURCHASE_SOURCE_LABELS: Record<AssetPurchaseSource, string> = {
  OPENING_BALANCE: "Opening Balance / Direct",
  PURCHASE_BILL: "Purchase Bill",
};

export const BOOK_DEPRECIATION_METHODS = ["WDV", "SLM"] as const;
export type BookDepreciationMethod = (typeof BOOK_DEPRECIATION_METHODS)[number];

export type FixedAssetStatus = "ACTIVE" | "DISPOSED" | "WRITTEN_OFF";
export type DepreciationRunStatus = "POSTED" | "REVERSED";

export interface FixedAssetItem {
  id: number;
  branchId?: number | null;
  assetCode: string;
  name: string;
  description?: string | null;
  pool: DepreciationPool;
  poolDescription?: string | null;
  purchaseDate: string;
  purchaseDateNp?: string | null;
  inUseDate?: string | null;
  purchaseSource: AssetPurchaseSource;
  linkedPurchaseBillId?: number | null;
  linkedLoanId?: number | null;
  bookDepreciationMethod: BookDepreciationMethod;
  bookDepreciationRate?: number | null;
  assetAccountId?: number | null;
  accumulatedDepAccountId?: number | null;
  originalCost: number;
  salvageValue: number;
  openingWdv: number;
  currentWdv: number;
  accumulatedDepreciation: number;
  depreciationRate: number;
  usefulLifeYears?: number | null;
  status: FixedAssetStatus;
  disposalDate?: string | null;
  disposalProceeds?: number | null;
}

export interface DepreciationScheduleItem {
  pool: DepreciationPool;
  poolDescription: string;
  depreciationRate: number;
  openingWdv: number;
  additionsDuringYear: number;
  admissibleAdditions: number;
  unabsorbedAdditions: number;
  disposalsDuringYear: number;
  depreciationBase: number;
  depreciationAmount: number;
  closingWdv: number;
  assetCount: number;
}

export interface DepreciationRunItem {
  id: number;
  fiscalYearId: number;
  fiscalYearCode?: string | null;
  assetId: number;
  assetCode?: string | null;
  assetName?: string | null;
  periodEndDate: string;
  depreciationAmount: number;
  openingWdv: number;
  closingWdv: number;
  voucherId?: number | null;
  voucherNumber?: string | null;
  reversalVoucherId?: number | null;
  status: DepreciationRunStatus;
}

export interface DepreciationRunResponse {
  fiscalYearCode?: string | null;
  totalDepreciation: number;
  voucherNumber?: string | null;
  voucherId?: number | null;
  poolSchedules: DepreciationScheduleItem[];
}

export interface Annex5PoolRow {
  pool: DepreciationPool;
  poolDescription: string;
  ratePercent: number;
  openingWdv: number;
  additionsGross: number;
  additionsFullTerm: number;
  additionsTwoThirds: number;
  additionsOneThird: number;
  absorbedAdditions: number;
  unabsorbedAdditions: number;
  disposals: number;
  depreciationBase: number;
  eligibleDepreciation: number;
  closingWdv: number;
  assetCount: number;
}

export interface Annex5ScheduleResponse {
  companyName: string;
  companyPan: string;
  fiscalYearId?: number | null;
  fiscalYearCode?: string | null;
  fromDate: string;
  toDate: string;
  pools: Annex5PoolRow[];
  totalOpeningWdv: number;
  totalAdditionsGross: number;
  totalAbsorbedAdditions: number;
  totalUnabsorbedAdditions: number;
  totalDisposals: number;
  totalDepreciationBase: number;
  totalEligibleDepreciation: number;
  totalClosingWdv: number;
}

export interface CreateFixedAssetRequest {
  assetCode: string;
  name: string;
  description?: string;
  pool: DepreciationPool;
  purchaseDate: string;
  inUseDate?: string;
  originalCost: number;
  salvageValue?: number;
  usefulLifeYears?: number;
  branchId?: number;
  purchaseSource?: AssetPurchaseSource;
  linkedPurchaseBillId?: number;
  linkedLoanId?: number;
  bookDepreciationMethod?: BookDepreciationMethod;
  bookDepreciationRate?: number;
  assetAccountId?: number;
  accumulatedDepAccountId?: number;
}

export interface UpdateFixedAssetRequest {
  name?: string;
  description?: string;
  inUseDate?: string;
  bookDepreciationMethod?: BookDepreciationMethod;
  bookDepreciationRate?: number;
  salvageValue?: number;
  usefulLifeYears?: number;
}

export interface DisposeFixedAssetRequest {
  disposalDate: string;
  disposalProceeds?: number;
  notes?: string;
}

export async function exportAnnex5Excel(fiscalYearId?: number): Promise<void> {
  await downloadBackendExport({
    url: "/finance/fixed-assets/annex-5/export/excel",
    params: fiscalYearId ? { fiscalYearId } : undefined,
    fallbackFilename: "annex-5-tax-depreciation.xlsx",
  });
}

export const fixedAssetApi = api.injectEndpoints({
  endpoints: (build) => ({
    getFixedAssets: build.query<
      FixedAssetItem[],
      { pool?: DepreciationPool } | void
    >({
      query: (params) => ({
        url: "/finance/fixed-assets",
        method: "GET",
        params: params ?? undefined,
      }),
      providesTags: [{ type: "FixedAsset", id: "LIST" }],
    }),

    getFixedAssetDetail: build.query<FixedAssetItem, number>({
      query: (id) => ({
        url: `/finance/fixed-assets/${id}`,
        method: "GET",
      }),
      providesTags: (_r, _e, id) => [{ type: "FixedAsset", id }],
    }),

    createFixedAsset: build.mutation<FixedAssetItem, CreateFixedAssetRequest>({
      query: (body) => ({
        url: "/finance/fixed-assets",
        method: "POST",
        data: body,
      }),
      invalidatesTags: [
        { type: "FixedAsset", id: "LIST" },
        { type: "FixedAsset", id: "DEP_SCHEDULE" },
        { type: "FixedAsset", id: "ANNEX_5" },
      ],
    }),

    updateFixedAsset: build.mutation<
      FixedAssetItem,
      { id: number; body: UpdateFixedAssetRequest }
    >({
      query: ({ id, body }) => ({
        url: `/finance/fixed-assets/${id}`,
        method: "PUT",
        data: body,
      }),
      invalidatesTags: (_r, _e, { id }) => [
        { type: "FixedAsset", id },
        { type: "FixedAsset", id: "LIST" },
        { type: "FixedAsset", id: "DEP_SCHEDULE" },
        { type: "FixedAsset", id: "ANNEX_5" },
      ],
    }),

    disposeFixedAsset: build.mutation<
      FixedAssetItem,
      { id: number; body: DisposeFixedAssetRequest }
    >({
      query: ({ id, body }) => ({
        url: `/finance/fixed-assets/${id}/dispose`,
        method: "POST",
        data: body,
      }),
      invalidatesTags: (_r, _e, { id }) => [
        { type: "FixedAsset", id },
        { type: "FixedAsset", id: "LIST" },
        { type: "FixedAsset", id: "DEP_SCHEDULE" },
        { type: "FixedAsset", id: "ANNEX_5" },
      ],
    }),

    getDepreciationSchedule: build.query<
      DepreciationScheduleItem[],
      { fiscalYearCode?: string } | void
    >({
      query: (params) => ({
        url: "/finance/fixed-assets/depreciation-schedule",
        method: "GET",
        params: params ?? undefined,
      }),
      providesTags: [{ type: "FixedAsset", id: "DEP_SCHEDULE" }],
    }),

    getDepreciationRuns: build.query<DepreciationRunItem[], void>({
      query: () => ({
        url: "/finance/fixed-assets/depreciation-runs",
        method: "GET",
      }),
      providesTags: [{ type: "FixedAsset", id: "DEP_RUNS" }],
    }),

    getAnnex5Schedule: build.query<
      Annex5ScheduleResponse,
      { fiscalYearId?: number } | void
    >({
      query: (params) => ({
        url: "/finance/fixed-assets/annex-5",
        method: "GET",
        params: params ?? undefined,
      }),
      providesTags: [{ type: "FixedAsset", id: "ANNEX_5" }],
    }),

    postDepreciation: build.mutation<
      DepreciationRunResponse,
      { fiscalYearCode?: string; branchId?: number } | void
    >({
      query: (params) => ({
        url: "/finance/fixed-assets/post-depreciation",
        method: "POST",
        params: params ?? undefined,
      }),
      invalidatesTags: [
        { type: "FixedAsset", id: "LIST" },
        { type: "FixedAsset", id: "DEP_SCHEDULE" },
        { type: "FixedAsset", id: "DEP_RUNS" },
        { type: "FixedAsset", id: "ANNEX_5" },
        { type: "JournalVoucher", id: "LIST" },
        "GeneralLedger",
        "FinancialReports",
      ],
    }),

    undoDepreciation: build.mutation<DepreciationRunItem, number>({
      query: (runId) => ({
        url: `/finance/fixed-assets/depreciation-runs/${runId}/undo`,
        method: "POST",
      }),
      invalidatesTags: [
        { type: "FixedAsset", id: "LIST" },
        { type: "FixedAsset", id: "DEP_SCHEDULE" },
        { type: "FixedAsset", id: "DEP_RUNS" },
        { type: "FixedAsset", id: "ANNEX_5" },
        { type: "JournalVoucher", id: "LIST" },
        "GeneralLedger",
        "FinancialReports",
      ],
    }),
  }),
});

export const {
  useGetFixedAssetsQuery,
  useGetFixedAssetDetailQuery,
  useCreateFixedAssetMutation,
  useUpdateFixedAssetMutation,
  useDisposeFixedAssetMutation,
  useGetDepreciationScheduleQuery,
  useGetDepreciationRunsQuery,
  useGetAnnex5ScheduleQuery,
  usePostDepreciationMutation,
  useUndoDepreciationMutation,
} = fixedAssetApi;

