import { api } from "./api";
import { axiosInstance } from "./http-client";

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
  branchId?: number;
  includeAllBranches?: boolean;
}

export interface BatchReconcileRequest {
  accountId: number;
  lines: ReconcileLineRequest[];
  branchId?: number;
  includeAllBranches?: boolean;
}

export interface UnreconcileLineParams {
  lineId: number;
  branchId?: number;
  includeAllBranches?: boolean;
}

export interface GetBankReconciliationStatementParams {
  accountId: number;
  asOfDate?: string;
  reconciled?: boolean;
  branchId?: number;
  includeAllBranches?: boolean;
}

function buildBranchParams(branchId?: number, includeAllBranches?: boolean): Record<string, string> {
  const params: Record<string, string> = {};
  if (branchId !== undefined) params.branchId = String(branchId);
  if (includeAllBranches) params.includeAllBranches = "true";
  return params;
}

export async function exportBankReconciliationCsv(
  params: GetBankReconciliationStatementParams
): Promise<Blob> {
  const queryParams: Record<string, string> = {
    accountId: String(params.accountId),
    ...buildBranchParams(params.branchId, params.includeAllBranches),
  };
  if (params.asOfDate) queryParams.asOfDate = params.asOfDate;
  if (params.reconciled !== undefined) queryParams.reconciled = String(params.reconciled);

  const response = await axiosInstance.get<Blob>("/finance/reconciliation/statement/export/csv", {
    params: queryParams,
    responseType: "blob",
  });
  return response.data;
}

export const bankReconciliationApi = api.injectEndpoints({
  endpoints: (build) => ({
    getBankReconciliationStatement: build.query<
      BankReconciliationStatement,
      GetBankReconciliationStatementParams
    >({
      query: ({ accountId, asOfDate, reconciled, branchId, includeAllBranches }) => {
        const params: Record<string, string> = {
          accountId: String(accountId),
          ...buildBranchParams(branchId, includeAllBranches),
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
      query: ({ branchId, includeAllBranches, ...body }) => ({
        url: "/finance/reconciliation/lines/reconcile",
        method: "POST",
        params: buildBranchParams(branchId, includeAllBranches),
        data: body,
      }),
      invalidatesTags: ["BankReconciliation"],
    }),

    unreconcileLine: build.mutation<BankReconciliationLine, number | UnreconcileLineParams>({
      query: (arg) => {
        const lineId = typeof arg === "number" ? arg : arg.lineId;
        const params =
          typeof arg === "number"
            ? {}
            : buildBranchParams(arg.branchId, arg.includeAllBranches);
        return {
          url: `/finance/reconciliation/lines/${lineId}/unreconcile`,
          method: "POST",
          params,
        };
      },
      invalidatesTags: ["BankReconciliation"],
    }),

    batchReconcile: build.mutation<BankReconciliationLine[], BatchReconcileRequest>({
      query: ({ branchId, includeAllBranches, ...body }) => ({
        url: "/finance/reconciliation/batch-reconcile",
        method: "POST",
        params: buildBranchParams(branchId, includeAllBranches),
        data: body,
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
