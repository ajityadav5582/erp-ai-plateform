import { api } from "./api";
import type { PageResponse } from "@/types/api";

export const ADJUSTMENT_TYPES = ["INCREASE", "DECREASE"] as const;
export type AdjustmentType = (typeof ADJUSTMENT_TYPES)[number];

export const ADJUSTMENT_REASONS = [
  "DAMAGED",
  "EXPIRED",
  "THEFT",
  "STOCK_TAKE_DISCREPANCY",
  "INTERNAL_USE",
  "OTHER",
] as const;
export type StockAdjustmentReason = (typeof ADJUSTMENT_REASONS)[number];

export const ADJUSTMENT_REASON_LABELS: Record<StockAdjustmentReason, string> = {
  DAMAGED: "Damaged Goods",
  EXPIRED: "Expired Stock",
  THEFT: "Theft / Lost",
  STOCK_TAKE_DISCREPANCY: "Stock Audit Discrepancy",
  INTERNAL_USE: "Internal Company Use",
  OTHER: "Other Adjustment",
};

export const ADJUSTMENT_STATUSES = ["DRAFT", "POSTED", "CANCELLED"] as const;
export type StockAdjustmentStatus = (typeof ADJUSTMENT_STATUSES)[number];

export interface StockAdjustmentLine {
  id?: number;
  itemId: number;
  itemSku?: string;
  itemName?: string;
  unitId: number;
  unitCode?: string;
  adjustmentType: AdjustmentType;
  quantity: number;
  unitCost?: number;
  lineTotal?: number;
  notes?: string;
}

export interface StockAdjustment {
  id: number;
  tenantId: number;
  companyId: number;
  adjustmentNumber: string;
  warehouseId: number;
  warehouseCode?: string;
  warehouseName?: string;
  adjustmentDate: string;
  reason: StockAdjustmentReason;
  status: StockAdjustmentStatus;
  totalCost: number;
  notes?: string;
  postedAt?: string;
  postedBy?: string;
  cancelledAt?: string;
  cancelledBy?: string;
  lines: StockAdjustmentLine[];
  version: number;
}

export interface CreateStockAdjustmentRequest {
  warehouseId: number;
  adjustmentDate: string;
  reason: StockAdjustmentReason;
  notes?: string;
  lines: {
    itemId: number;
    unitId: number;
    adjustmentType: AdjustmentType;
    quantity: number;
    unitCost?: number;
    notes?: string;
  }[];
}

export interface GetAdjustmentsParams {
  page?: number;
  size?: number;
  sort?: string;
  warehouseId?: number;
  status?: StockAdjustmentStatus;
  term?: string;
}

const BASE_URL = "/inventory/adjustments";

export const stockAdjustmentApi = api.injectEndpoints({
  endpoints: (build) => ({
    getStockAdjustments: build.query<PageResponse<StockAdjustment>, GetAdjustmentsParams | void>({
      query: (params) => ({
        url: BASE_URL,
        method: "GET",
        params: params ?? {},
      }),
      providesTags: (result) =>
        result
          ? [
              ...result.content.map(({ id }) => ({ type: "StockAdjustment" as const, id })),
              { type: "StockAdjustment", id: "LIST" },
            ]
          : [{ type: "StockAdjustment", id: "LIST" }],
    }),

    getStockAdjustment: build.query<StockAdjustment, number>({
      query: (id) => ({ url: `${BASE_URL}/${id}`, method: "GET" }),
      providesTags: (_r, _e, id) => [{ type: "StockAdjustment", id }],
    }),

    createStockAdjustment: build.mutation<StockAdjustment, CreateStockAdjustmentRequest>({
      query: (body) => ({ url: BASE_URL, method: "POST", data: body }),
      invalidatesTags: [{ type: "StockAdjustment", id: "LIST" }],
    }),

    postStockAdjustment: build.mutation<StockAdjustment, number>({
      query: (id) => ({ url: `${BASE_URL}/${id}/post`, method: "POST" }),
      invalidatesTags: (_r, _e, id) => [
        { type: "StockAdjustment", id },
        { type: "StockAdjustment", id: "LIST" },
      ],
    }),

    cancelStockAdjustment: build.mutation<StockAdjustment, number>({
      query: (id) => ({ url: `${BASE_URL}/${id}/cancel`, method: "POST" }),
      invalidatesTags: (_r, _e, id) => [
        { type: "StockAdjustment", id },
        { type: "StockAdjustment", id: "LIST" },
      ],
    }),
  }),
});

export const {
  useGetStockAdjustmentsQuery,
  useGetStockAdjustmentQuery,
  useCreateStockAdjustmentMutation,
  usePostStockAdjustmentMutation,
  useCancelStockAdjustmentMutation,
} = stockAdjustmentApi;

