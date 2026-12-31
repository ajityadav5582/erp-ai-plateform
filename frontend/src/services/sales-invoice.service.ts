import { api } from "./api";
import type { PageResponse } from "@/types/api";

/** Mirrors the backend `SalesInvoiceStatus` enum. */
export const SALES_INVOICE_STATUSES = [
  "DRAFT",
  "ISSUED",
  "PARTIALLY_PAID",
  "PAID",
  "CANCELLED",
] as const;
export type SalesInvoiceStatus = (typeof SALES_INVOICE_STATUSES)[number];

export const SALES_INVOICE_STATUS_LABELS: Record<SalesInvoiceStatus, string> = {
  DRAFT: "Draft",
  ISSUED: "Issued",
  PARTIALLY_PAID: "Partially Paid",
  PAID: "Paid",
  CANCELLED: "Cancelled",
};

/** Mirrors the backend `VatType` enum. */
export const VAT_TYPES = ["TAXABLE", "EXEMPT", "ZERO_RATED", "EXPORT"] as const;
export type VatType = (typeof VAT_TYPES)[number];

export const SALES_INVOICE_TYPES = ["TAX_INVOICE", "ABBREVIATED_TAX_INVOICE"] as const;
export type SalesInvoiceType = (typeof SALES_INVOICE_TYPES)[number];

export const VAT_TYPE_LABELS: Record<VatType, string> = {
  TAXABLE: "Taxable",
  EXEMPT: "Exempt",
  ZERO_RATED: "Zero-rated",
  EXPORT: "Export",
};

export interface SalesInvoiceLine {
  id: number;
  lineNumber: number;
  itemId: number;
  itemCode: string;
  itemName: string;
  uomCode: string;
  quantity: number;
  unitPrice: number;
  discountPercentage: number;
  vatType: VatType;
  vatRate: number;
  lineAmount: number;
  vatAmount: number;
  exciseAmount?: number;
  description: string | null;
  batchNumber?: string | null;
  expiryDate?: string | null;
  serialNumber?: string | null;
  warrantyUntil?: string | null;
  freeQty?: number;
}

export interface SalesInvoice {
  id: number;
  tenantId: number;
  companyId: number;
  invoiceNumber: string;
  fiscalYearId: number | null;
  branchId: number | null;
  salesOrderId: number;
  soNumber: string;
  deliveryId: number | null;
  deliveryNumber: string | null;
  customerId: number;
  customerCode: string;
  customerName: string;
  customerPanNumber: string | null;
  invoiceDate: string;
  invoiceDateNp: string;
  transactionDate?: string | null;
  transactionDateNp?: string | null;
  dueDate: string | null;
  isTaxInvoice: boolean;
  invoiceType?: SalesInvoiceType;
  currency: string;
  status: SalesInvoiceStatus;
  subtotalAmount: number;
  exciseAmount?: number;
  taxableAmount: number;
  exemptAmount: number;
  zeroRatedAmount: number;
  vatAmount: number;
  totalAmount: number;
  paidAmount: number;
  balanceAmount: number;
  notes: string | null;
  paymentMethod?: string | null;
  lines: SalesInvoiceLine[];
  issuedAt?: string | null;
  issuedBy?: string | null;
  createdAt?: string | null;
  printCount?: number;
  firstPrintedAt?: string | null;
  printedBy?: string | null;
  lastPrintedAt?: string | null;
  lastPrintedBy?: string | null;
  printPaperSize?: string | null;
  billFormat?: string | null;
  version: number;
}

/** The printable IRD tax-invoice view (mandatory fields + QR payload). */
export interface TaxInvoiceLineView {
  lineNumber: number;
  hsCode?: string | null;
  itemCode: string;
  itemName: string;
  uomCode: string;
  quantity: number;
  unitPrice: number;
  discountPercentage: number;
  vatType: VatType;
  vatRate: number;
  lineAmount: number;
  vatAmount: number;
  exciseAmount?: number;
  batchNumber?: string | null;
  expiryDate?: string | null;
  serialNumber?: string | null;
  warrantyUntil?: string | null;
  freeQty?: number;
}

export interface TaxInvoiceView {
  documentTitle: string;
  sellerName: string;
  sellerPan: string;
  sellerAddress: string;
  buyerName: string;
  buyerPan: string;
  buyerAddress: string;
  invoiceNumber: string;
  invoiceDateAd: string;
  invoiceDateNp: string;
  status: SalesInvoiceStatus;
  currency: string;
  lines: TaxInvoiceLineView[];
  subtotal: number;
  exciseAmount?: number;
  discountAmount?: number;
  taxableAmount?: number;
  exemptAmount?: number;
  vatAmount: number;
  total: number;
  fiscalYear?: string;
  paymentMethod?: string;
  qrPayload: string;
  printCount?: number;
  firstPrintedAt?: string | null;
  printedBy?: string | null;
  issuedAt?: string | null;
  issuedBy?: string | null;
  transactionDate?: string | null;
  transactionDateNp?: string | null;
  printPaperSize?: string | null;
  billFormat?: string | null;
  originalInvoiceNumber?: string | null;
  originalInvoiceDateAd?: string | null;
  originalInvoiceDateNp?: string | null;
  documentReason?: string | null;
  stampImageUrl?: string | null;
  signatureImageUrl?: string | null;
  stampSignatureSize?: string | null;
  stampOnInvoices?: boolean;
  stampOnReceipts?: boolean;
  stampOnNotes?: boolean;
}

export interface SalesInvoiceReprintResponse {
  isCopyOfOriginal: boolean;
  copyNumber: number;
  printCount: number;
  firstPrintedAt?: string | null;
  printPaperSize?: string | null;
}

export interface InvoiceLineRequest {
  itemId: number;
  uomCode: string;
  quantity: number;
  unitPrice: number;
  discountPercentage?: number;
  vatType: VatType;
  vatRate?: number;
  description?: string;
  exciseAmount?: number;
  batchNumber?: string;
  serialNumbers?: string[];
  freeQty?: number;
}

export interface CreateInvoiceRequest {
  salesOrderId: number;
  deliveryId?: number;
  invoiceDate: string;
  transactionDate?: string;
  dueDate?: string;
  notes?: string;
  lines: InvoiceLineRequest[];
  invoiceType?: SalesInvoiceType;
}

export interface CreateDirectSalesInvoiceRequest {
  customerId?: number | null;
  customerName?: string | null;
  customerPanNumber?: string | null;
  branchId?: number | null;
  warehouseId?: number | null;
  invoiceDate: string;
  transactionDate?: string;
  dueDate?: string | null;
  isSettled?: boolean;
  paymentMethod?: string | null;
  paymentReference?: string | null;
  notes?: string | null;
  lines: InvoiceLineRequest[];
  invoiceType?: SalesInvoiceType;
}

export interface InvoiceDecisionRequest {
  reason: string;
}

export interface InvoiceDateConstraints {
  today: string;
  fiscalYearStartDate: string | null;
  fiscalYearEndDate: string | null;
  fiscalYearLocked: boolean;
  fiscalYearCode: string | null;
  booksStartDate: string | null;
  booksLockDate: string | null;
  lastIssuedInvoiceDate: string | null;
  effectiveMinDate: string | null;
  effectiveMaxDate: string | null;
}

export interface GetInvoicesParams {
  page?: number;
  size?: number;
  sort?: string;
  customerId?: number;
  branchId?: number;
  includeAllBranches?: boolean;
}

const BASE_URL = "/sales/invoices";

function normalizeInvoiceList(payload: unknown): SalesInvoice[] {
  const outer = payload && typeof payload === "object" ? payload as Record<string, unknown> : {};
  const value = outer.data ?? payload;
  if (Array.isArray(value)) return value as SalesInvoice[];
  if (value && typeof value === "object") {
    const content = (value as Record<string, unknown>).content;
    if (Array.isArray(content)) return content as SalesInvoice[];
  }
  return [];
}

export const salesInvoiceApi = api.injectEndpoints({
  endpoints: (build) => ({
    getInvoices: build.query<PageResponse<SalesInvoice>, GetInvoicesParams | void>({
      query: (params) => ({ url: BASE_URL, method: "GET", params: params ?? {} }),
      providesTags: (result) => [
        ...(result?.content.map((i) => ({ type: "SalesInvoice" as const, id: i.id })) ?? []),
        "SalesInvoice",
      ],
    }),

    getOutstandingInvoices: build.query<SalesInvoice[], void>({
      query: () => ({ url: `${BASE_URL}/outstanding`, method: "GET" }),
      transformResponse: (response: unknown) => normalizeInvoiceList(response),
      providesTags: ["SalesInvoice"],
    }),

    getInvoicedOrderIds: build.query<number[], void>({
      query: () => ({ url: `${BASE_URL}/invoiced-order-ids`, method: "GET" }),
      providesTags: ["SalesInvoice"],
    }),

    getInvoice: build.query<SalesInvoice, number>({
      query: (id) => ({ url: `${BASE_URL}/${id}`, method: "GET" }),
      providesTags: (_r, _e, id) => [{ type: "SalesInvoice", id }, "SalesInvoice"],
    }),

    getTaxInvoiceView: build.query<TaxInvoiceView, number>({
      query: (id) => ({ url: `${BASE_URL}/${id}/tax-invoice`, method: "GET" }),
      providesTags: (_r, _e, id) => [{ type: "SalesInvoice", id }],
    }),

    createInvoice: build.mutation<SalesInvoice, CreateInvoiceRequest>({
      query: (body) => ({ url: BASE_URL, method: "POST", data: body }),
      invalidatesTags: ["SalesInvoice", "SalesOrder"],
    }),

    createDirectInvoice: build.mutation<SalesInvoice, CreateDirectSalesInvoiceRequest>({
      query: (body) => ({ url: `${BASE_URL}/direct`, method: "POST", data: body }),
      invalidatesTags: ["SalesInvoice"],
    }),

    issueInvoice: build.mutation<SalesInvoice, number>({
      query: (id) => ({ url: `${BASE_URL}/${id}/issue`, method: "POST" }),
      invalidatesTags: (_r, _e, id) => [{ type: "SalesInvoice", id }, "SalesInvoice"],
    }),

    cancelInvoice: build.mutation<
      SalesInvoice,
      { id: number; data: InvoiceDecisionRequest }
    >({
      query: ({ id, data }) => ({ url: `${BASE_URL}/${id}/cancel`, method: "POST", data }),
      invalidatesTags: (_r, _e, { id }) => [{ type: "SalesInvoice", id }, "SalesInvoice"],
    }),

    reprintInvoice: build.mutation<
      SalesInvoiceReprintResponse,
      number | { id: number; paperSize?: string }
    >({
      query: (arg) => {
        const id = typeof arg === "number" ? arg : arg.id;
        const paperSize = typeof arg === "number" ? undefined : arg.paperSize;
        return {
          url: `${BASE_URL}/${id}/reprint`,
          method: "POST",
          params: paperSize ? { paperSize } : undefined,
        };
      },
      invalidatesTags: (_r, _e, arg) => {
        const id = typeof arg === "number" ? arg : arg.id;
        return [{ type: "SalesInvoice", id }];
      },
    }),

    getInvoiceDateConstraints: build.query<
      InvoiceDateConstraints,
      { branchId?: number; fiscalYearId?: number } | void
    >({
      query: (params) => ({
        url: `${BASE_URL}/date-constraints`,
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["SalesInvoice"],
    }),
  }),
});

export const {
  useGetInvoicesQuery,
  useGetOutstandingInvoicesQuery,
  useGetInvoicedOrderIdsQuery,
  useGetInvoiceQuery,
  useGetTaxInvoiceViewQuery,
  useCreateInvoiceMutation,
  useCreateDirectInvoiceMutation,
  useIssueInvoiceMutation,
  useCancelInvoiceMutation,
  useReprintInvoiceMutation,
  useGetInvoiceDateConstraintsQuery,
} = salesInvoiceApi;
