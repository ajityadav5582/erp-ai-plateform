import { api } from "./api";

export type PdcDirection = "RECEIVED" | "ISSUED";
export type PdcSourceType = "CUSTOMER_RECEIPT" | "SUPPLIER_PAYMENT" | "STANDALONE";
export type PdcPartyType = "CUSTOMER" | "SUPPLIER" | "OTHER";
export type PdcStatus = "PENDING" | "DEPOSITED" | "CLEARED" | "BOUNCED" | "CANCELLED";
export type PdcDueFilter = "ALL" | "DUE_TODAY" | "OVERDUE" | "UPCOMING_7D";

export interface PdcCheque {
  id: number;
  branchId: number | null;
  fiscalYearId: number | null;
  direction: PdcDirection;
  sourceType: PdcSourceType;
  sourceId: number | null;
  chequeNumber: string;
  chequeDate: string;
  chequeDateNp: string;
  drawerBankName: string | null;
  bankBranch: string | null;
  partyType: PdcPartyType;
  partyId: number | null;
  partyName: string;
  depositAccountId: number | null;
  depositAccountCode: string | null;
  depositAccountName: string | null;
  amount: number;
  bounceCharges: number;
  status: PdcStatus;
  dueAlertStatus: string;
  depositedAt: string | null;
  clearedAt: string | null;
  bouncedAt: string | null;
  bounceReason: string | null;
  remarks: string | null;
  pdcVoucherId: number | null;
  pdcVoucherNumber: string | null;
  clearingVoucherId: number | null;
  clearingVoucherNumber: string | null;
  bounceVoucherId: number | null;
  bounceVoucherNumber: string | null;
  chequePrintedAt: string | null;
  chequePrintedCount: number;
  payeeName: string | null;
  acPayeeOnly: boolean;
  createdAt: string;
  createdBy: string | null;
  version: number;
}

export interface PdcSummary {
  dueTodayCount: number;
  dueTodayAmount: number;
  overdueCount: number;
  overdueAmount: number;
  upcoming7DaysCount: number;
  upcoming7DaysAmount: number;
  pendingReceivedCount: number;
  pendingReceivedAmount: number;
  pendingIssuedCount: number;
  pendingIssuedAmount: number;
  depositedCount: number;
  depositedAmount: number;
}

export interface PdcPageResponse {
  content: PdcCheque[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export type GetPdcsParams = {
  direction?: PdcDirection;
  status?: PdcStatus;
  dueFilter?: PdcDueFilter;
  search?: string;
  branchId?: number;
  includeAllBranches?: boolean;
  page?: number;
  size?: number;
};

export interface CreatePdcRequest {
  direction: PdcDirection;
  chequeNumber: string;
  chequeDate: string;
  drawerBankName?: string;
  bankBranch?: string;
  partyType: PdcPartyType;
  partyId?: number;
  partyName: string;
  depositAccountId?: number;
  amount: number;
  branchId?: number;
  recordDate?: string;
  remarks?: string;
}

export interface DepositPdcRequest {
  depositAccountId?: number;
  depositDate?: string;
  remarks?: string;
}

export interface ClearPdcRequest {
  depositAccountId?: number;
  clearDate?: string;
  remarks?: string;
}

export interface BouncePdcRequest {
  bounceReason: string;
  bounceCharges?: number;
  bounceDate?: string;
}

export interface CancelPdcRequest {
  reason?: string;
  cancelDate?: string;
}

const BASE_URL = "/finance/pdc";

export const pdcApi = api.injectEndpoints({
  endpoints: (build) => ({
    getPdcSummary: build.query<
      PdcSummary,
      { branchId?: number; includeAllBranches?: boolean } | void
    >({
      query: (params) => ({
        url: `${BASE_URL}/summary`,
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["Finance", "JournalVoucher"],
    }),

    getPdcs: build.query<PdcPageResponse, GetPdcsParams | void>({
      query: (params) => ({
        url: BASE_URL,
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["Finance", "JournalVoucher"],
    }),

    createStandalonePdc: build.mutation<PdcCheque, CreatePdcRequest>({
      query: (data) => ({
        url: BASE_URL,
        method: "POST",
        data,
      }),
      invalidatesTags: ["Finance", "JournalVoucher"],
    }),

    depositPdc: build.mutation<PdcCheque, { id: number; data: DepositPdcRequest }>({
      query: ({ id, data }) => ({
        url: `${BASE_URL}/${id}/deposit`,
        method: "POST",
        data,
      }),
      invalidatesTags: ["Finance", "JournalVoucher"],
    }),

    clearPdc: build.mutation<PdcCheque, { id: number; data: ClearPdcRequest }>({
      query: ({ id, data }) => ({
        url: `${BASE_URL}/${id}/clear`,
        method: "POST",
        data,
      }),
      invalidatesTags: ["Finance", "JournalVoucher", "BankReconciliation"],
    }),

    bouncePdc: build.mutation<PdcCheque, { id: number; data: BouncePdcRequest }>({
      query: ({ id, data }) => ({
        url: `${BASE_URL}/${id}/bounce`,
        method: "POST",
        data,
      }),
      invalidatesTags: ["Finance", "JournalVoucher", "BankReconciliation"],
    }),

    cancelPdc: build.mutation<PdcCheque, { id: number; data: CancelPdcRequest }>({
      query: ({ id, data }) => ({
        url: `${BASE_URL}/${id}/cancel`,
        method: "POST",
        data,
      }),
      invalidatesTags: ["Finance", "JournalVoucher"],
    }),
  }),
});

export const {
  useGetPdcSummaryQuery,
  useGetPdcsQuery,
  useCreateStandalonePdcMutation,
  useDepositPdcMutation,
  useClearPdcMutation,
  useBouncePdcMutation,
  useCancelPdcMutation,
} = pdcApi;
