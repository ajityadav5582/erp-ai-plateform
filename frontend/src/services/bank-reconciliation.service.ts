import { api } from "./api";

export interface BankReconciliationLine {
  lineId: number;
  voucherId: number;
  voucherNumber: string;
  voucherDate: string;
  voucherDateNp: string;
  narration: string;
  referenceNo: string | null;
  debitAmount: number;
  creditAmount: number;
  isReconciled: boolean;
  clearedAt: string | null;
  bankReference: string | null;
  reconciledBy: string | null;
  reconciledAt: string | null;
}

export interface BankReconciliationStatement {
  accountId: number;
  accountCode: string;
  accountName: string;
  currency: string;
  asOfDate: string;
  asOfDateNp: string;
  glBookBalance: number;
  totalUnclearedDeposits: number;
  totalUnclearedCheques: number;
  expectedBankBalance: number;
  unclearedDepositsCount: number;
  unclearedChequesCount: number;
  reconciledCount: number;
  lines: BankReconciliationLine[];
}

export interface ReconcileLineRequest {
  lineId: number;
  clearedDate?: string;
  bankReference?: string;
}

export interface BatchReconcileRequest {
  accountId: number;
  lines: ReconcileLineRequest[];
}

export interface GetBankReconciliationStatementParams {
  accountId: number;
  asOfDate?: string;
  reconciled?: boolean;
}

export const bankReconciliationApi = api.injectEndpoints({
  endpoints: (build) => ({
    getBankReconciliationStatement: build.query<
      BankReconciliationStatement,
      GetBankReconciliationStatementParams
    >({
      query: ({ accountId, asOfDate, reconciled }) => {
        const params: Record<string, string> = {
          accountId: String(accountId),
        };
        if (asOfDate) params.asOfDate = asOfDate;
        if (reconciled !== undefined) params.reconciled = String(reconciled);
        return {
          url: "/finance/reconciliation/statement",
          method: "GET",
          params,
        };
      },
      providesTags: (_res, _err, arg) => [
        { type: "BankReconciliation", id: arg.accountId },
        "BankReconciliation",
      ],
    }),

    reconcileLine: build.mutation<BankReconciliationLine, ReconcileLineRequest>({
      query: (request) => ({
        url: "/finance/reconciliation/lines/reconcile",
        method: "POST",
        data: request,
      }),
      invalidatesTags: ["BankReconciliation"],
    }),

    unreconcileLine: build.mutation<BankReconciliationLine, number>({
      query: (lineId) => ({
        url: `/finance/reconciliation/lines/${lineId}/unreconcile`,
        method: "POST",
      }),
      invalidatesTags: ["BankReconciliation"],
    }),

    batchReconcile: build.mutation<BankReconciliationLine[], BatchReconcileRequest>({
      query: (request) => ({
        url: "/finance/reconciliation/batch-reconcile",
        method: "POST",
        data: request,
      }),
      invalidatesTags: ["BankReconciliation"],
    }),
  }),
});

export const {
  useGetBankReconciliationStatementQuery,
  useReconcileLineMutation,
  useUnreconcileLineMutation,
  useBatchReconcileMutation,
} = bankReconciliationApi;
