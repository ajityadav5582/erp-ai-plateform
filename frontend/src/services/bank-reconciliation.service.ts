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
}

export interface BatchReconcileRequest {
  accountId: number;
  lines: ReconcileLineRequest[];
}

export const bankReconciliationService = {
  getStatement: async (
    accountId: number,
    asOfDate?: string,
    reconciled?: boolean
  ): Promise<BankReconciliationStatement> => {
    const params = new URLSearchParams();
    params.set("accountId", String(accountId));
    if (asOfDate) params.set("asOfDate", asOfDate);
    if (reconciled !== undefined) params.set("reconciled", String(reconciled));

    const response = await axiosInstance.get<BankReconciliationStatement>(
      `/finance/reconciliation/statement?${params.toString()}`
    );
    return response.data;
  },

  reconcileLine: async (request: ReconcileLineRequest): Promise<BankReconciliationLine> => {
    const response = await axiosInstance.post<BankReconciliationLine>(
      "/finance/reconciliation/lines/reconcile",
      request
    );
    return response.data;
  },

  unreconcileLine: async (lineId: number): Promise<BankReconciliationLine> => {
    const response = await axiosInstance.post<BankReconciliationLine>(
      `/finance/reconciliation/lines/${lineId}/unreconcile`
    );
    return response.data;
  },

  batchReconcile: async (request: BatchReconcileRequest): Promise<BankReconciliationLine[]> => {
    const response = await axiosInstance.post<BankReconciliationLine[]>(
      "/finance/reconciliation/batch-reconcile",
      request
    );
    return response.data;
  },
};
