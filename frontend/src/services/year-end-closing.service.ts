import { api } from "./api";

export interface AccountClosingLine {
  accountId: number;
  accountCode: string;
  accountName: string;
  rootType: "REVENUE" | "EXPENSE" | "ASSET" | "LIABILITY" | "EQUITY";
  currentBalance: number;
  closingAction: "DEBIT" | "CREDIT";
  closingAmount: number;
}

export interface AccountRolloverLine {
  accountId: number;
  accountCode: string;
  accountName: string;
  rootType: "REVENUE" | "EXPENSE" | "ASSET" | "LIABILITY" | "EQUITY";
  currentOpeningBalance: number;
  closingBalance: number;
  newOpeningBalance: number;
}

export interface YearEndClosingPreview {
  fiscalYearId: number;
  fiscalYearCode: string;
  fiscalYearName: string;
  startDate: string;
  endDate: string;
  startDateNp: string;
  endDateNp: string;
  totalRevenue: number;
  totalExpense: number;
  netProfitOrLoss: number;
  isProfit: boolean;
  retainedEarningsAccountId: number | null;
  retainedEarningsAccountCode: string | null;
  retainedEarningsAccountName: string | null;
  nominalAccountsToClose: AccountClosingLine[];
  balanceSheetAccountsToRoll: AccountRolloverLine[];
  draftVoucherCount: number;
  canClose: boolean;
  warnings: string[];
}

export interface ExecuteYearEndClosingRequest {
  fiscalYearId: number;
  nextFiscalYearId?: number;
  closingDate?: string;
  narration?: string;
}

export interface YearEndClosingResult {
  closingVoucherId: number;
  closingVoucherNumber: string;
  netProfitOrLoss: number;
  isProfit: boolean;
  retainedEarningsAccountCode: string;
  nominalAccountsClosedCount: number;
  balanceSheetAccountsRolledCount: number;
  closedFiscalYearCode: string;
  activatedFiscalYearCode: string | null;
  message: string;
}

const BASE_URL = "/finance/year-end-closing";

export const yearEndClosingApi = api.injectEndpoints({
  endpoints: (build) => ({
    getYearEndPreview: build.query<YearEndClosingPreview, number>({
      query: (fiscalYearId) => ({
        url: `${BASE_URL}/preview`,
        method: "GET",
        params: { fiscalYearId },
      }),
      providesTags: ["Finance", "JournalVoucher"],
    }),
    executeYearEndClosing: build.mutation<YearEndClosingResult, ExecuteYearEndClosingRequest>({
      query: (body) => ({
        url: `${BASE_URL}/execute`,
        method: "POST",
        data: body,
      }),
      invalidatesTags: [
        "Finance",
        "CompanyFiscalYear",
        "ChartOfAccounts",
        "JournalVoucher",
        "FinancialReports",
      ],
    }),
  }),
});

export const {
  useGetYearEndPreviewQuery,
  useExecuteYearEndClosingMutation,
} = yearEndClosingApi;

