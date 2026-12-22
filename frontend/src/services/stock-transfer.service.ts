import { api } from "./api";
import type { PageResponse } from "@/types/api";

export const TRANSFER_STATUSES = ["DRAFT", "DISPATCHED", "RECEIVED", "CANCELLED"] as const;
export type StockTransferStatus = (typeof TRANSFER_STATUSES)[number];

export interface StockTransferLine {
  id?: number;
  lineNumber: number;
  itemId: number;
  itemSku?: string;
  itemName?: string;
  uomId: number;
  uomCode?: string;
  requestedQuantity: number;
  dispatchedQuantity?: number;
  receivedQuantity?: number;
  unitCost?: number;
  notes?: string;
}

export interface StockTransfer {
  id: number;
  transferNumber: string;
  transferDate: string;
  sourceWarehouseId: number;
  sourceWarehouseName?: string;
  sourceWarehouseCode?: string | null;
  sourceBranchId?: number | null;
  sourceBranchName?: string | null;
  sourceBranchCode?: string | null;
  destinationWarehouseId: number;
  destinationWarehouseName?: string;
  destinationWarehouseCode?: string | null;
  destinationBranchId?: number | null;
  destinationBranchName?: string | null;
  destinationBranchCode?: string | null;
  status: StockTransferStatus;
  notes?: string;
  dispatchedAt?: string;
  dispatchedBy?: string;
  receivedAt?: string;
  receivedBy?: string;
  cancelledAt?: string;
  cancelledBy?: string;
  cancellationReason?: string;
  lines: StockTransferLine[];
}

export interface CreateStockTransferLineRequest {
  itemId: number;
  uomId?: number;
  uomCode?: string;
  requestedQuantity: number;
  unitCost?: number;
  notes?: string;
}

export interface CreateStockTransferRequest {
  sourceWarehouseId: number;
  destinationWarehouseId: number;
  transferDate: string;
  notes?: string;
  lines: CreateStockTransferLineRequest[];
}

export const stockTransferApi = api.injectEndpoints({
  endpoints: (builder) => ({
    getStockTransfers: builder.query<
      PageResponse<StockTransfer>,
      {
        page?: number;
        size?: number;
        sort?: string;
        sourceWarehouseId?: number;
        destinationWarehouseId?: number;
        status?: StockTransferStatus;
        term?: string;
        includeAllBranches?: boolean;
      }
    >({
      query: (params) => ({
        url: "/inventory/stock-transfers",
        method: "GET",
        params,
      }),
      providesTags: (result) =>
        result
          ? [
              ...result.content.map(({ id }) => ({ type: "StockTransfer" as const, id })),
              { type: "StockTransfer", id: "LIST" },
            ]
          : [{ type: "StockTransfer", id: "LIST" }],
    }),

    getStockTransferById: builder.query<StockTransfer, number>({
      query: (id) => ({
        url: `/inventory/stock-transfers/${id}`,
        method: "GET",
      }),
      providesTags: (_res, _err, id) => [{ type: "StockTransfer", id }],
    }),

    createStockTransfer: builder.mutation<StockTransfer, CreateStockTransferRequest>({
      query: (data) => ({
        url: "/inventory/stock-transfers",
        method: "POST",
        data,
      }),
      invalidatesTags: [{ type: "StockTransfer", id: "LIST" }],
    }),

    dispatchStockTransfer: builder.mutation<StockTransfer, number>({
      query: (id) => ({
        url: `/inventory/stock-transfers/${id}/dispatch`,
        method: "POST",
      }),
      invalidatesTags: (_res, _err, id) => [
        { type: "StockTransfer", id },
        { type: "StockTransfer", id: "LIST" },
        { type: "StockBalance", id: "LIST" },
      ],
    }),

    receiveStockTransfer: builder.mutation<StockTransfer, number>({
      query: (id) => ({
        url: `/inventory/stock-transfers/${id}/receive`,
        method: "POST",
      }),
      invalidatesTags: (_res, _err, id) => [
        { type: "StockTransfer", id },
        { type: "StockTransfer", id: "LIST" },
        { type: "StockBalance", id: "LIST" },
      ],
    }),

    cancelStockTransfer: builder.mutation<StockTransfer, { id: number; reason?: string }>({
      query: ({ id, reason }) => ({
        url: `/inventory/stock-transfers/${id}/cancel`,
        method: "POST",
        data: reason ? { reason } : {},
      }),
      invalidatesTags: (_res, _err, { id }) => [
        { type: "StockTransfer", id },
        { type: "StockTransfer", id: "LIST" },
        { type: "StockBalance", id: "LIST" },
      ],
    }),
  }),
});

export const {
  useGetStockTransfersQuery,
  useGetStockTransferByIdQuery,
  useCreateStockTransferMutation,
  useDispatchStockTransferMutation,
  useReceiveStockTransferMutation,
  useCancelStockTransferMutation,
} = stockTransferApi;
