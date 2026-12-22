import { api } from "./api";
import type { PageResponse } from "@/types/api";

/** Mirrors the backend `PaymentMethod` enum. */
export const PAYMENT_METHODS = [
  "CASH",
  "BANK_TRANSFER",
  "CHEQUE",
  "CARD",
  "DIGITAL_WALLET",
  "OTHER",
] as const;
export type PaymentMethod = (typeof PAYMENT_METHODS)[number];

export const PAYMENT_METHOD_LABELS: Record<PaymentMethod, string> = {
  CASH: "Cash",
  BANK_TRANSFER: "Bank Transfer",
  CHEQUE: "Cheque",
  CARD: "Card",
  DIGITAL_WALLET: "Digital Wallet",
  OTHER: "Other",
};

/** Mirrors the backend `ReceiptStatus` enum. */
export const RECEIPT_STATUSES = ["POSTED", "PENDING_CLEARANCE", "BOUNCED", "CANCELLED"] as const;
export type ReceiptStatus = (typeof RECEIPT_STATUSES)[number];

export const RECEIPT_STATUS_LABELS: Record<ReceiptStatus, string> = {
  POSTED: "Posted",
  PENDING_CLEARANCE: "Pending Clearance",
  BOUNCED: "Bounced",
  CANCELLED: "Cancelled",
};

export interface ReceiptAllocation {
  id?: number;
  invoiceId: number;
  invoiceNumber?: string;
  allocatedAmount: number;
  discountAmount?: number;
  notes?: string;
}

export interface CustomerReceipt {
  id: number;
  tenantId: number;
  companyId: number;
  receiptNumber: string;
  fiscalYearId: number | null;
  branchId: number | null;
  invoiceId?: number | null;
  invoiceNumber?: string | null;
  customerId: number;
  customerCode: string;
  customerName: string;
  amount: number;
  unallocatedAmount?: number;
  allocations?: ReceiptAllocation[];
  paymentMethod: PaymentMethod;
  receiptDate: string;
  reference: string | null;
  notes: string | null;
  status: ReceiptStatus;
  chequeDate?: string | null;
  bounceReason?: string | null;
  version: number;
}

export interface CreateReceiptRequest {
  invoiceId?: number;
  customerId?: number;
  amount: number;
  paymentMethod: PaymentMethod;
  receiptDate: string;
  reference?: string;
  notes?: string;
  allocations?: ReceiptAllocation[];
  autoAllocate?: boolean;
  chequeDate?: string;
  isPostDated?: boolean;
}

export interface ApplyCustomerAdvanceRequest {
  advanceReceiptId: number;
  salesInvoiceId?: number;
  amountToApply: number;
  discountAmount?: number;
  notes?: string;
  autoAllocate?: boolean;
}

export interface ReceiptDecisionRequest {
  reason: string;
}

export interface GetReceiptsParams {
  page?: number;
  size?: number;
  sort?: string;
  customerId?: number;
  branchId?: number;
  includeAllBranches?: boolean;
}

const BASE_URL = "/sales/receipts";

function normalizeReceiptPage(payload: unknown): PageResponse<CustomerReceipt> {
  const outer = payload && typeof payload === "object" ? payload as Record<string, unknown> : {};
  const value = outer.data ?? payload;
  if (Array.isArray(value)) {
    return { content: value as CustomerReceipt[], totalElements: value.length, totalPages: value.length ? 1 : 0,
      size: value.length, number: 0, first: true, last: true, empty: value.length === 0 };
  }
  const page = value && typeof value === "object" ? value as Record<string, unknown> : {};
  const content = Array.isArray(page.content) ? page.content as CustomerReceipt[] : [];
  const totalElements = typeof page.totalElements === "number" ? page.totalElements : content.length;
  return { content, totalElements,
    totalPages: typeof page.totalPages === "number" ? page.totalPages : (content.length ? 1 : 0),
    size: typeof page.size === "number" ? page.size : content.length,
    number: typeof page.number === "number" ? page.number : 0,
    first: typeof page.first === "boolean" ? page.first : true,
    last: typeof page.last === "boolean" ? page.last : true,
    empty: typeof page.empty === "boolean" ? page.empty : content.length === 0 };
}

export const customerReceiptApi = api.injectEndpoints({
  endpoints: (build) => ({
    getReceipts: build.query<PageResponse<CustomerReceipt>, GetReceiptsParams | void>({
      query: (params) => ({ url: BASE_URL, method: "GET", params: params ?? {} }),
      transformResponse: (response: unknown) => normalizeReceiptPage(response),
      providesTags: (result) => [
        ...(result?.content.map((r) => ({ type: "CustomerReceipt" as const, id: r.id })) ?? []),
        "CustomerReceipt",
      ],
    }),

    getReceiptsByCustomer: build.query<
      PageResponse<CustomerReceipt>,
      { customerId: number; page?: number; size?: number; sort?: string }
    >({
      query: ({ customerId, ...params }) => ({
        url: `${BASE_URL}/by-customer`,
        method: "GET",
        params: { customerId, ...(params ?? {}) },
      }),
      providesTags: (result) => [
        ...(result?.content.map((r) => ({ type: "CustomerReceipt" as const, id: r.id })) ?? []),
        "CustomerReceipt",
      ],
    }),

    getReceipt: build.query<CustomerReceipt, number>({
      query: (id) => ({ url: `${BASE_URL}/${id}`, method: "GET" }),
      providesTags: (_r, _e, id) => [{ type: "CustomerReceipt", id }, "CustomerReceipt"],
    }),

    createReceipt: build.mutation<CustomerReceipt, CreateReceiptRequest>({
      query: (body) => ({ url: BASE_URL, method: "POST", data: body }),
      invalidatesTags: ["CustomerReceipt", "SalesInvoice", "CustomerStatement", "Aging"],
    }),

    cancelReceipt: build.mutation<
      CustomerReceipt,
      { id: number; data: ReceiptDecisionRequest }
    >({
      query: ({ id, data }) => ({ url: `${BASE_URL}/${id}/cancel`, method: "POST", data }),
      invalidatesTags: (_r, _e, { id }) => [
        { type: "CustomerReceipt", id },
        "CustomerReceipt",
        "SalesInvoice",
        "CustomerStatement",
        "Aging",
      ],
    }),

    clearCheque: build.mutation<CustomerReceipt, number>({
      query: (id) => ({ url: `${BASE_URL}/${id}/clear-cheque`, method: "POST" }),
      invalidatesTags: (_r, _e, id) => [
        { type: "CustomerReceipt", id }, "CustomerReceipt", "SalesInvoice", "CustomerStatement", "Aging",
      ],
    }),

    bounceCheque: build.mutation<CustomerReceipt, { id: number; bounceReason: string }>({
      query: ({ id, bounceReason }) => ({
        url: `${BASE_URL}/${id}/bounce-cheque`, method: "POST", data: { reason: bounceReason },
      }),
      invalidatesTags: (_r, _e, { id }) => [
        { type: "CustomerReceipt", id }, "CustomerReceipt", "SalesInvoice", "CustomerStatement", "Aging",
      ],
    }),

    applyAdvance: build.mutation<CustomerReceipt, ApplyCustomerAdvanceRequest>({
      query: (body) => ({ url: `${BASE_URL}/apply-advance`, method: "POST", data: body }),
      invalidatesTags: ["CustomerReceipt", "SalesInvoice", "CustomerStatement", "Aging"],
    }),
  }),
});

export const {
  useGetReceiptsQuery,
  useGetReceiptsByCustomerQuery,
  useGetReceiptQuery,
  useCreateReceiptMutation,
  useCancelReceiptMutation,
  useClearChequeMutation,
  useBounceChequeMutation,
  useApplyAdvanceMutation,
} = customerReceiptApi;
