import { api } from "./api";
import { downloadBackendExport } from "@/lib/export-utils";

export const LENDER_TYPES = ["BANK", "BFI", "PERSON", "COMPANY", "OWNER"] as const;
export type LenderType = (typeof LENDER_TYPES)[number];

export const LENDER_TYPE_LABELS: Record<LenderType, string> = {
  BANK: "Commercial Bank",
  BFI: "BFI / Finance Co.",
  PERSON: "Individual / Person",
  COMPANY: "Private Company",
  OWNER: "Owner / Director",
};

export const LOAN_TYPES = [
  "TERM_EMI",
  "HIRE_PURCHASE",
  "INTEREST_ONLY",
  "OVERDRAFT",
] as const;
export type LoanType = (typeof LOAN_TYPES)[number];

export const LOAN_TYPE_LABELS: Record<LoanType, string> = {
  TERM_EMI: "Term Loan (EMI)",
  HIRE_PURCHASE: "Hire Purchase",
  INTEREST_ONLY: "Interest-Only",
  OVERDRAFT: "Overdraft / Revolving",
};

export const DISBURSEMENT_MODES = [
  "BANK_CASH",
  "OPENING_BALANCE",
  "STRAIGHT_TO_SUPPLIER",
] as const;
export type DisbursementMode = (typeof DISBURSEMENT_MODES)[number];

export const DISBURSEMENT_MODE_LABELS: Record<DisbursementMode, string> = {
  BANK_CASH: "Bank / Cash Disbursement",
  OPENING_BALANCE: "Opening Balance Migration",
  STRAIGHT_TO_SUPPLIER: "Direct to Supplier",
};

export const LOAN_STATUSES = ["ACTIVE", "CLOSED"] as const;
export type LoanStatus = (typeof LOAN_STATUSES)[number];

export const LOAN_PAYMENT_TYPES = [
  "INSTALMENT",
  "EXTRA_REPAYMENT",
  "INTEREST_ADDED",
] as const;
export type LoanPaymentType = (typeof LOAN_PAYMENT_TYPES)[number];

export const LOAN_PAYMENT_TYPE_LABELS: Record<LoanPaymentType, string> = {
  INSTALMENT: "Scheduled Instalment",
  EXTRA_REPAYMENT: "Extra Repayment",
  INTEREST_ADDED: "Interest Added (Capitalized)",
};

export type LoanPaymentStatus = "POSTED" | "CANCELLED";

export interface LoanItem {
  id: number;
  tenantId: number;
  companyId: number;
  branchId?: number | null;
  fiscalYearId?: number | null;
  loanNumber: string;
  lenderType: LenderType;
  lenderName: string;
  lenderPan?: string | null;
  loanType: LoanType;
  disbursementMode: DisbursementMode;
  ledgerAccountId?: number | null;
  linkedPurchaseBillId?: number | null;
  principalAmount: number;
  outstandingPrincipal: number;
  sanctionedLimit?: number | null;
  processingFee: number;
  baseRate: number;
  premiumRate: number;
  annualInterestRate: number;
  tenureMonths: number;
  instalmentsPaidOpening: number;
  instalmentsPaidTotal: number;
  remainingInstalments: number;
  disbursementDate: string;
  firstDueDate?: string | null;
  nextDueDate?: string | null;
  emiAmount: number;
  withholdTdsOnInterest: boolean;
  tdsRate: number;
  currencyCode: string;
  status: LoanStatus;
  overdue: boolean;
  notes?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface LoanKpiSummary {
  totalOwed: number;
  monthlyInstalments: number;
  overdueCount: number;
  nextInstalment?: {
    loanId: number;
    loanNumber: string;
    lenderName: string;
    dueDate: string;
    amount: number;
  } | null;
}

export interface LoanListResponse {
  summary: LoanKpiSummary;
  loans: LoanItem[];
}

export interface LoanScheduleLine {
  instalmentNo: number;
  dueDate: string;
  openingBalance: number;
  interest: number;
  principal: number;
  emi: number;
  closingBalance: number;
  overdue: boolean;
}

export interface LoanRateHistoryItem {
  id: number;
  effectiveDate: string;
  baseRate: number;
  premiumRate: number;
  annualInterestRate: number;
  recalculatedEmi?: number | null;
  reason?: string | null;
}

export interface LoanPaymentItem {
  id: number;
  loanId: number;
  paymentNumber: string;
  paymentType: LoanPaymentType;
  paymentDate: string;
  principalAmount: number;
  interestAmount: number;
  penalCharges: number;
  tdsAmount: number;
  netAmountPaid: number;
  bankAccountId?: number | null;
  bankReference?: string | null;
  voucherId?: number | null;
  tdsDeposited: boolean;
  status: LoanPaymentStatus;
}

export interface LoanDetailResponse {
  loan: LoanItem;
  schedule: LoanScheduleLine[];
  rateHistory: LoanRateHistoryItem[];
  payments: LoanPaymentItem[];
}

export interface YearEndInterestItem {
  loanId: number;
  loanNumber: string;
  lenderName: string;
  loanType: LoanType;
  outstandingPrincipal: number;
  annualInterestRate: number;
  fromDate: string;
  toDate: string;
  daysAccrued: number;
  accruedInterest: number;
  booked: boolean;
  accrualVoucherId?: number | null;
  reversalVoucherId?: number | null;
  reversalDate: string;
}

export interface YearEndInterestPreviewResponse {
  fiscalYearId: number;
  fiscalYearCode: string;
  periodEndDate: string;
  reversalDate: string;
  totalAccruedInterest: number;
  pendingCount: number;
  bookedCount: number;
  items: YearEndInterestItem[];
}

export interface LoanStatementLine {
  date: string;
  reference: string;
  entryType: string;
  description: string;
  receivedAmount: number;
  principalRepaid: number;
  interestAmount: number;
  penalCharges: number;
  tdsAmount: number;
  netPaid: number;
  runningBalance: number;
}

export interface LoanStatementResponse {
  loanId: number;
  loanNumber: string;
  lenderName: string;
  loanType: LoanType;
  currencyCode: string;
  fiscalYearId?: number | null;
  fiscalYearCode?: string | null;
  fromDate: string;
  toDate: string;
  openingBalance: number;
  lines: LoanStatementLine[];
  totalReceived: number;
  totalPrincipalRepaid: number;
  totalInterest: number;
  totalTds: number;
  closingBalance: number;
}

export interface LoansReportRow {
  loanId: number;
  loanNumber: string;
  lenderType: LenderType;
  lenderName: string;
  loanType: LoanType;
  status: LoanStatus;
  annualInterestRate: number;
  openingBalance: number;
  receivedAmount: number;
  principalRepaid: number;
  interestAmount: number;
  tdsAmount: number;
  closingBalance: number;
  shortTermBalance: number;
  longTermBalance: number;
}

export interface LoansSummaryReportResponse {
  fiscalYearId?: number | null;
  fiscalYearCode?: string | null;
  fromDate: string;
  toDate: string;
  totalOpeningBalance: number;
  totalReceived: number;
  totalPrincipalRepaid: number;
  totalInterest: number;
  totalTds: number;
  totalClosingBalance: number;
  totalShortTerm: number;
  totalLongTerm: number;
  rows: LoansReportRow[];
}

export interface CreateLoanRequest {
  branchId?: number;
  fiscalYearId?: number;
  loanNumber?: string;
  lenderType: LenderType;
  lenderName: string;
  lenderPan?: string;
  loanType: LoanType;
  disbursementMode: DisbursementMode;
  ledgerAccountId?: number;
  bankAccountId?: number;
  linkedPurchaseBillId?: number;
  principalAmount: number;
  outstandingPrincipal?: number;
  sanctionedLimit?: number;
  processingFee?: number;
  baseRate?: number;
  premiumRate?: number;
  annualInterestRate?: number;
  tenureMonths?: number;
  instalmentsPaidOpening?: number;
  disbursementDate: string;
  firstDueDate?: string;
  emiAmount?: number;
  withholdTdsOnInterest?: boolean;
  tdsRate?: number;
  currencyCode?: string;
  notes?: string;
}

export interface RecordLoanPaymentRequest {
  paymentType: LoanPaymentType;
  paymentDate: string;
  principalAmount?: number;
  interestAmount?: number;
  penalCharges?: number;
  bankAccountId?: number;
  bankReference?: string;
}

export interface ChangeLoanRateRequest {
  effectiveDate: string;
  baseRate?: number;
  premiumRate?: number;
  annualInterestRate?: number;
  reason?: string;
}

export interface UpdateLoanRequest {
  lenderName: string;
  lenderPan?: string;
  notes?: string;
  sanctionedLimit?: number;
  firstDueDate?: string;
  tenureMonths?: number;
  withholdTdsOnInterest?: boolean;
  tdsRate?: number;
}

export function isTdsDefaultForLender(lenderType: LenderType): boolean {
  return lenderType !== "BANK" && lenderType !== "BFI";
}

export function previewLoanEmi(
  loanType: LoanType,
  principal: number,
  annualRatePercent: number,
  months: number
): number {
  if (!Number.isFinite(principal) || principal <= 0) return 0;
  if (loanType === "OVERDRAFT" || !Number.isFinite(months) || months <= 0) {
    return 0;
  }
  const safeRate =
    Number.isFinite(annualRatePercent) && annualRatePercent > 0 ? annualRatePercent : 0;
  if (loanType === "INTEREST_ONLY") {
    return Math.round(((principal * safeRate) / 1200) * 100) / 100;
  }
  if (safeRate === 0) {
    return Math.round((principal / months) * 100) / 100;
  }
  const r = safeRate / 1200;
  const factor = Math.pow(1 + r, months);
  const emi = (principal * r * factor) / (factor - 1);
  return Math.round(emi * 100) / 100;
}

export async function exportLoansReportExcel(fiscalYearId?: number): Promise<void> {
  await downloadBackendExport({
    url: "/finance/loans/report/export/excel",
    params: fiscalYearId ? { fiscalYearId } : undefined,
    fallbackFilename: "loans-summary-report.xlsx",
  });
}

export async function exportLoanStatementExcel(
  loanId: number,
  loanNumber: string,
  fiscalYearId?: number
): Promise<void> {
  await downloadBackendExport({
    url: `/finance/loans/${loanId}/statement/export/excel`,
    params: fiscalYearId ? { fiscalYearId } : undefined,
    fallbackFilename: `loan-statement-${loanNumber.toLowerCase()}.xlsx`,
  });
}

export const loanApi = api.injectEndpoints({
  endpoints: (build) => ({
    getLoans: build.query<
      LoanListResponse,
      { branchId?: number; status?: LoanStatus; loanType?: LoanType } | void
    >({
      query: (params) => ({
        url: "/finance/loans",
        method: "GET",
        params: params ?? undefined,
      }),
      providesTags: [{ type: "Loan", id: "LIST" }],
    }),

    getLoanDetail: build.query<LoanDetailResponse, number>({
      query: (id) => ({
        url: `/finance/loans/${id}`,
        method: "GET",
      }),
      providesTags: (_r, _e, id) => [{ type: "Loan", id }],
    }),

    getYearEndInterest: build.query<
      YearEndInterestPreviewResponse,
      { fiscalYearId?: number } | void
    >({
      query: (params) => ({
        url: "/finance/loans/year-end-interest",
        method: "GET",
        params: params ?? undefined,
      }),
      providesTags: [{ type: "Loan", id: "YEAR_END" }],
    }),

    bookYearEndInterest: build.mutation<
      YearEndInterestPreviewResponse,
      { fiscalYearId: number; loanIds?: number[] }
    >({
      query: (body) => ({
        url: "/finance/loans/year-end-interest/book",
        method: "POST",
        data: body,
      }),
      invalidatesTags: [
        { type: "Loan", id: "YEAR_END" },
        { type: "JournalVoucher", id: "LIST" },
        "GeneralLedger",
        "FinancialReports",
      ],
    }),

    getLoanStatement: build.query<
      LoanStatementResponse,
      { loanId: number; fiscalYearId?: number }
    >({
      query: ({ loanId, fiscalYearId }) => ({
        url: `/finance/loans/${loanId}/statement`,
        method: "GET",
        params: fiscalYearId ? { fiscalYearId } : undefined,
      }),
      providesTags: (_r, _e, { loanId }) => [{ type: "Loan", id: loanId }],
    }),

    getLoansSummaryReport: build.query<
      LoansSummaryReportResponse,
      { fiscalYearId?: number } | void
    >({
      query: (params) => ({
        url: "/finance/loans/report",
        method: "GET",
        params: params ?? undefined,
      }),
      providesTags: [{ type: "Loan", id: "LIST" }],
    }),

    createLoan: build.mutation<LoanItem, CreateLoanRequest>({
      query: (body) => ({
        url: "/finance/loans",
        method: "POST",
        data: body,
      }),
      invalidatesTags: [
        { type: "Loan", id: "LIST" },
        { type: "Loan", id: "YEAR_END" },
        { type: "JournalVoucher", id: "LIST" },
        "GeneralLedger",
        "FinancialReports",
        "ChartOfAccounts",
        "PurchaseInvoice",
      ],
    }),

    updateLoan: build.mutation<
      LoanItem,
      { loanId: number; body: UpdateLoanRequest }
    >({
      query: ({ loanId, body }) => ({
        url: `/finance/loans/${loanId}`,
        method: "PUT",
        data: body,
      }),
      invalidatesTags: (_r, _e, { loanId }) => [
        { type: "Loan", id: loanId },
        { type: "Loan", id: "LIST" },
        { type: "Loan", id: "YEAR_END" },
      ],
    }),

    recordLoanPayment: build.mutation<
      LoanPaymentItem,
      { loanId: number; body: RecordLoanPaymentRequest }
    >({
      query: ({ loanId, body }) => ({
        url: `/finance/loans/${loanId}/payments`,
        method: "POST",
        data: body,
      }),
      invalidatesTags: (_r, _e, { loanId }) => [
        { type: "Loan", id: loanId },
        { type: "Loan", id: "LIST" },
        { type: "Loan", id: "YEAR_END" },
        { type: "JournalVoucher", id: "LIST" },
        "GeneralLedger",
        "FinancialReports",
      ],
    }),

    cancelLoanPayment: build.mutation<
      LoanPaymentItem,
      { loanId: number; paymentId: number; reason?: string }
    >({
      query: ({ loanId, paymentId, reason }) => ({
        url: `/finance/loans/${loanId}/payments/${paymentId}/cancel`,
        method: "POST",
        data: reason ? { reason } : {},
      }),
      invalidatesTags: (_r, _e, { loanId }) => [
        { type: "Loan", id: loanId },
        { type: "Loan", id: "LIST" },
        { type: "Loan", id: "YEAR_END" },
        { type: "JournalVoucher", id: "LIST" },
        "GeneralLedger",
        "FinancialReports",
      ],
    }),

    changeLoanRate: build.mutation<
      LoanDetailResponse,
      { loanId: number; body: ChangeLoanRateRequest }
    >({
      query: ({ loanId, body }) => ({
        url: `/finance/loans/${loanId}/change-rate`,
        method: "POST",
        data: body,
      }),
      invalidatesTags: (_r, _e, { loanId }) => [
        { type: "Loan", id: loanId },
        { type: "Loan", id: "LIST" },
      ],
    }),

    closeLoan: build.mutation<LoanItem, number>({
      query: (loanId) => ({
        url: `/finance/loans/${loanId}/close`,
        method: "POST",
      }),
      invalidatesTags: (_r, _e, loanId) => [
        { type: "Loan", id: loanId },
        { type: "Loan", id: "LIST" },
        { type: "Loan", id: "YEAR_END" },
      ],
    }),
  }),
});

export const {
  useGetLoansQuery,
  useGetLoanDetailQuery,
  useGetYearEndInterestQuery,
  useBookYearEndInterestMutation,
  useGetLoanStatementQuery,
  useGetLoansSummaryReportQuery,
  useCreateLoanMutation,
  useUpdateLoanMutation,
  useRecordLoanPaymentMutation,
  useCancelLoanPaymentMutation,
  useChangeLoanRateMutation,
  useCloseLoanMutation,
} = loanApi;
