import { api } from "./api";
import type { PageResponse } from "@/types/api";

/**
 * Mirrors the backend `GoodsReceiptStatus` enum.
 *
 * There is no DRAFT: a receipt is created already posted, because receiving is the
 * point at which the goods physically arrive. A client that offered a "save as draft"
 * action would be inventing a state the server cannot store.
 */
export const GOODS_RECEIPT_STATUSES = ["POSTED", "CANCELLED"] as const;
export type GoodsReceiptStatus = (typeof GOODS_RECEIPT_STATUSES)[number];

export const GOODS_RECEIPT_STATUS_LABELS: Record<GoodsReceiptStatus, string> = {
  POSTED: "Posted",
  CANCELLED: "Cancelled",
};

export function formatGoodsReceiptStatus(
  status: string | null | undefined
): string {
  if (!status) return "—";
  return GOODS_RECEIPT_STATUS_LABELS[status as GoodsReceiptStatus] ?? status;
}

/** Mirrors the nested `GoodsReceiptResponse.Line` record. */
export interface GoodsReceiptLine {
  id: number;
  lineNumber: number;
  /** The order line this receipt satisfies. */
  purchaseOrderLineId: number;
  itemId: number;
  itemCode: string;
  itemName: string;
  uomCode: string;
  receivedQuantity: number;
  freeQty?: number;
  unitPrice: number;
  lineAmount: number;
  /**
   * Where this line's quantity actually landed. Equals the note's warehouse except
   * on a genuinely split consignment, where one challan was offloaded at two sites.
   * Non-null on every line, because stock cannot be posted against a line that does
   * not say where the goods went.
   */
  warehouseId: number | null;
  remarks: string | null;
  customsValue?: number | null;
  customsDuty?: number;
  volumeCbm?: number;
  weightKg?: number;
  landedCostAllocated?: number;
  effectiveUnitCost?: number;
  batchNumber?: string | null;
  manufacturedDate?: string | null;
  expiryDate?: string | null;
}

/** Mirrors the backend `GoodsReceiptResponse` record. */
export interface GoodsReceipt {
  id: number;
  grnNumber: string;
  tenantId: number;
  companyId: number;
  branchId: number;
  fiscalYearId: number;
  /** The order this receipt was raised against. */
  purchaseOrderId: number;
  poNumber: string;
  receiptDate: string;
  supplierId: number;
  supplierCode: string;
  supplierName: string;
  currency: string;
  status: GoodsReceiptStatus;
  /** Whether this receipt's stock movement has been landed in Inventory. */
  stockPostStatus?: "PENDING" | "POSTED" | "FAILED";
  /** Why the last stock post failed, shown to the operator retrying it. */
  stockPostError?: string | null;
  /** Net value of the goods received on this note. */
  receivedAmount: number;
  /**
   * The site the note is filed under. Always resolved by the time the note is
   * posted - an explicit choice at the gate, the order's nomination, or refused.
   */
  warehouseId: number;
  warehouseCode: string | null;
  warehouseName: string | null;
  deliveryChallanNo: string | null;
  notes: string | null;
  postedAt: string | null;
  postedBy: string | null;
  cancellationReason: string | null;
  /** Supplier invoice number if this receipt has already been invoiced, else null. */
  invoiceNumber: string | null;
  createdAt: string;
  lines: GoodsReceiptLine[];
  isImport?: boolean;
  customsDeclarationNo?: string | null;
  customsDeclarationDate?: string | null;
  customsDeclarationDateNp?: string | null;
}

/** One arriving order line, mirroring the backend `LineRequest` record. */
export interface GoodsReceiptLineRequest {
  lineNumber: number;
  /**
   * How much of this line physically arrived. Omit it to receive the whole
   * outstanding quantity, which is the common complete-delivery case.
   */
  receivedQuantity?: number;
  /**
   * Overrides the note's warehouse for this line only - the split-consignment case,
   * where part of a single challan was offloaded at a second site. Omit it and the
   * line takes the note's warehouse.
   */
  warehouseId?: number;
  remarks?: string;
  batchNumber?: string;
  manufacturedDate?: string;
  expiryDate?: string;
  serialNumbers?: string[];
  customsValue?: number;
  customsDuty?: number;
  volumeCbm?: number;
  weightKg?: number;
  freeQty?: number;
}

/**
 * Mirrors the backend `CreateGoodsReceiptRequest` record.
 *
 * A quantity may now be sent per line. Partial receipt used to be refused outright,
 * on the reasoning that a caller-supplied quantity could let the receipt note and the
 * order disagree about what is still outstanding. That disagreement is prevented by
 * construction instead: the server bounds every quantity by the order line's
 * outstanding quantity, and the order is the only writer of `receivedQuantity`.
 *
 * Without it, recording a short delivery meant booking the ordered quantity and
 * correcting it afterwards, and `PARTIALLY_RECEIVED` was unreachable on both the
 * line and the header.
 *
 * `lines` takes precedence over `lineNumbers`; send one or the other. Omitting both
 * receives every outstanding line in full.
 */
export interface CreateGoodsReceiptRequest {
  purchaseOrderId: number;
  /** Defaults to today server-side when omitted. */
  receiptDate?: string;
  /**
   * Where the goods physically landed. Omit it when the goods went to the site's
   * nominated warehouse, which is the common case; state it when reality differs -
   * the nominated site is full, the driver was rerouted, the order nominated none.
   *
   * A receipt with neither this nor a nomination on the order is refused: a received
   * quantity that names no site cannot be posted as stock, and posting it against an
   * assumed site is how stock ends up on a floor nobody is counting.
   */
  warehouseId?: number;
  /** Frozen onto the note alongside the id so it keeps printing what it received. */
  warehouseCode?: string;
  warehouseName?: string;
  /** Short deliveries. Wins over `lineNumbers` when both are sent. */
  lines?: GoodsReceiptLineRequest[];
  /** Compact complete-delivery form: these lines, in full. */
  lineNumbers?: number[];
  deliveryChallanNo?: string;
  notes?: string;
  isImport?: boolean;
  customsDeclarationNo?: string;
  customsDeclarationDate?: string;
  customsDeclarationDateNp?: string;
}

export type LandedCostAllocationMethod =
  | "BY_AMOUNT"
  | "BY_QUANTITY"
  | "BY_VOLUME"
  | "BY_WEIGHT";

export interface LandedCostItemRequest {
  chargeType: string;
  amount: number;
  vendorId?: number;
  vendorName?: string;
  referenceNumber?: string;
  description?: string;
}

export interface AllocateLandedCostRequest {
  allocationMethod: LandedCostAllocationMethod;
  expenses: LandedCostItemRequest[];
  lineDimensions?: Array<{
    goodsReceiptLineId?: number;
    lineNumber?: number;
    volumeCbm?: number;
    weightKg?: number;
  }>;
}

export interface LandedCostResponse {
  goodsReceiptId: number;
  grnNumber: string;
  totalLandedCostAllocated: number;
  expenses: Array<{
    id: number;
    chargeType: string;
    amount: number;
    vendorName: string | null;
    referenceNumber: string | null;
    description: string | null;
  }>;
  allocatedLines: Array<{
    lineId: number;
    lineNumber: number;
    itemCode: string;
    itemName: string;
    quantity: number;
    originalUnitPrice: number;
    landedCostAllocated: number;
    effectiveUnitCost: number;
    volumeCbm?: number;
    weightKg?: number;
    customsDuty?: number;
  }>;
}

export interface GetGoodsReceiptsParams {
  page?: number;
  size?: number;
  sort?: string;
}

const BASE_URL = "/procurement/goods-receipts";

/**
 * Goods receipt API endpoints with RTK Query caching and invalidation.
 *
 * Recording a receipt invalidates `PurchaseOrder` too: it moves the order's received
 * quantities and can advance the header to PARTIALLY_RECEIVED or RECEIVED, so an order
 * screen holding a pre-receipt copy would keep showing outstanding value that no longer
 * exists.
 */
export const goodsReceiptApi = api.injectEndpoints({
  endpoints: (build) => ({
    getGoodsReceipts: build.query<
      PageResponse<GoodsReceipt>,
      GetGoodsReceiptsParams | void
    >({
      query: (params) => ({
        url: BASE_URL,
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["GoodsReceipt"],
    }),

    getGoodsReceipt: build.query<GoodsReceipt, number>({
      query: (goodsReceiptId) => ({
        url: `${BASE_URL}/${goodsReceiptId}`,
        method: "GET",
      }),
      providesTags: (_result, _error, goodsReceiptId) => [
        { type: "GoodsReceipt", id: goodsReceiptId },
        "GoodsReceipt",
      ],
    }),

    /** The receipts raised against one purchase order. */
    getGoodsReceiptsByOrder: build.query<
      PageResponse<GoodsReceipt>,
      { purchaseOrderId: number } & GetGoodsReceiptsParams
    >({
      query: ({ purchaseOrderId, ...params }) => ({
        url: `${BASE_URL}/by-order/${purchaseOrderId}`,
        method: "GET",
        params,
      }),
      providesTags: (_result, _error, { purchaseOrderId }) => [
        { type: "GoodsReceipt", id: `order-${purchaseOrderId}` },
        "GoodsReceipt",
      ],
    }),

    recordGoodsReceipt: build.mutation<GoodsReceipt, CreateGoodsReceiptRequest>({
      query: (body) => ({
        url: BASE_URL,
        method: "POST",
        data: body,
      }),
      invalidatesTags: ["GoodsReceipt", "PurchaseOrder"],
    }),

    /**
     * Voids a receipt and hands its quantities back to the order.
     *
     * Both documents move together, which is why this invalidates `PurchaseOrder`
     * as well: a receipt posted against the wrong order leaves the order holding
     * quantities that never arrived, and cancelling is what puts them back.
     */
    cancelGoodsReceipt: build.mutation<
      GoodsReceipt,
      { goodsReceiptId: number; reason: string }
    >({
      query: ({ goodsReceiptId, ...body }) => ({
        url: `${BASE_URL}/${goodsReceiptId}/cancel`,
        method: "POST",
        data: body,
      }),
      invalidatesTags: ["GoodsReceipt", "PurchaseOrder"],
    }),

    /**
     * Re-attempts landing a receipt's stock movement in Inventory.
     *
     * For a receipt whose stock post failed (Inventory was unreachable when
     * the receipt was recorded). The call is idempotent on the Inventory side,
     * so retrying a receipt that in fact posted is a safe no-op.
     */
    retryGoodsReceiptStockPost: build.mutation<
      GoodsReceipt,
      number
    >({
      query: (goodsReceiptId) => ({
        url: `${BASE_URL}/${goodsReceiptId}/post-stock`,
        method: "POST",
      }),
      invalidatesTags: (_result, _error, goodsReceiptId) => [
        { type: "GoodsReceipt", id: goodsReceiptId },
        "GoodsReceipt",
        "Inventory",
      ],
    }),

    getLandedCosts: build.query<LandedCostResponse, number>({
      query: (goodsReceiptId) => ({
        url: `${BASE_URL}/${goodsReceiptId}/landed-costs`,
        method: "GET",
      }),
      providesTags: (_result, _error, goodsReceiptId) => [
        { type: "GoodsReceipt", id: goodsReceiptId },
      ],
    }),

    allocateLandedCosts: build.mutation<
      LandedCostResponse,
      { goodsReceiptId: number } & AllocateLandedCostRequest
    >({
      query: ({ goodsReceiptId, ...body }) => ({
        url: `${BASE_URL}/${goodsReceiptId}/landed-costs`,
        method: "POST",
        data: body,
      }),
      invalidatesTags: (_result, _error, { goodsReceiptId }) => [
        { type: "GoodsReceipt", id: goodsReceiptId },
        "GoodsReceipt",
        "Inventory",
      ],
    }),
  }),
});

export const {
  useGetGoodsReceiptsQuery,
  useGetGoodsReceiptQuery,
  useGetGoodsReceiptsByOrderQuery,
  useRecordGoodsReceiptMutation,
  useCancelGoodsReceiptMutation,
  useRetryGoodsReceiptStockPostMutation,
  useGetLandedCostsQuery,
  useAllocateLandedCostsMutation,
} = goodsReceiptApi;
