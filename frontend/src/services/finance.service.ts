import { api } from "./api";
import type { PageResponse } from "@/types/api";

// -------------------------------------------------------------
// Chart of Accounts Types
// -------------------------------------------------------------

export const ACCOUNT_ROOT_TYPES = [
  "ASSET",
  "LIABILITY",
  "EQUITY",
  "REVENUE",
  "EXPENSE",
] as const;
export type AccountRootType = (typeof ACCOUNT_ROOT_TYPES)[number];

export const ROOT_TYPE_LABELS: Record<AccountRootType, string> = {
  ASSET: "सम्पत्ति (Asset)",
  LIABILITY: "दायित्व (Liability)",
  EQUITY: "पूँजी (Equity)",
  REVENUE: "आम्दानी (Revenue)",
  EXPENSE: "खर्च (Expense)",
};

export type AccountClassification =
  | "CASH"
  | "BANK"
  | "DIGITAL_WALLET"
  | "CARD_CLEARING"
  | "ACCOUNTS_RECEIVABLE"
  | "INVENTORY"
  | "PREPAID_EXPENSE"
  | "INPUT_VAT"
  | "FIXED_ASSET"
  | "ACCUMULATED_DEPRECIATION"
  | "OTHER_CURRENT_ASSET"
  | "OTHER_NON_CURRENT_ASSET"
  | "ACCOUNTS_PAYABLE"
  | "CUSTOMER_ADVANCE"
  | "OUTPUT_VAT"
  | "TDS_PAYABLE"
  | "DUTIES_AND_TAXES"
  | "PAYROLL_PAYABLE"
  | "SHORT_TERM_BORROWING"
  | "LONG_TERM_BORROWING"
  | "OTHER_CURRENT_LIABILITY"
  | "OTHER_NON_CURRENT_LIABILITY"
  | "SHARE_CAPITAL"
  | "RETAINED_EARNINGS"
  | "DRAWINGS"
  | "OTHER_EQUITY"
  | "OPERATING_REVENUE"
  | "SALES_DISCOUNT"
  | "SALES_RETURN"
  | "NON_OPERATING_REVENUE"
  | "COST_OF_GOODS_SOLD"
  | "OPERATING_EXPENSE"
  | "PAYROLL_EXPENSE"
  | "DEPRECIATION_EXPENSE"
  | "FINANCIAL_EXPENSE"
  | "TAX_EXPENSE"
  | "OTHER_EXPENSE";

export const ACCOUNT_CLASSIFICATION_LABELS: Record<AccountClassification, string> = {
  CASH: "Cash in Hand (नगद मौज्दात)",
  BANK: "Bank Account (बैंक खाता)",
  DIGITAL_WALLET: "Digital Wallet / QR (डिजिटल वालेट)",
  CARD_CLEARING: "Card Clearing (कार्ड हिसाब)",
  ACCOUNTS_RECEIVABLE: "Accounts Receivable (उधारो असुली - आसामी)",
  INVENTORY: "Inventory Asset (मौज्दात सम्पत्ति)",
  PREPAID_EXPENSE: "Prepaid Expense (अग्रिम खर्च)",
  INPUT_VAT: "Input VAT Claim (खरिद भ्याट)",
  FIXED_ASSET: "Property, Plant & Equipment (स्थिर सम्पत्ति)",
  ACCUMULATED_DEPRECIATION: "Accumulated Depreciation (ह्रासकट्टी कोष)",
  OTHER_CURRENT_ASSET: "Other Current Asset (अन्य चालु सम्पत्ति)",
  OTHER_NON_CURRENT_ASSET: "Other Non-Current Asset (अन्य दीर्घकालीन सम्पत्ति)",
  ACCOUNTS_PAYABLE: "Accounts Payable (तिर्नुपर्ने हिसाब - साहु)",
  CUSTOMER_ADVANCE: "Customer Advance Deposit (अग्रिम ग्राहक भुक्तानी)",
  OUTPUT_VAT: "Output VAT (बिक्री भ्याट)",
  TDS_PAYABLE: "TDS Payable (कट्टी कर तिर्नुपर्ने)",
  DUTIES_AND_TAXES: "Duties & Taxes (अन्य कर तथा भन्सार महसुल)",
  PAYROLL_PAYABLE: "Payroll & Salaries Payable (कर्मचारी तलब दायित्व)",
  SHORT_TERM_BORROWING: "Short-Term Loans & Overdraft (अल्पकालीन ऋण)",
  LONG_TERM_BORROWING: "Long-Term Borrowings (दीर्घकालीन ऋण)",
  OTHER_CURRENT_LIABILITY: "Other Current Liability (अन्य चालु दायित्व)",
  OTHER_NON_CURRENT_LIABILITY: "Other Non-Current Liability (अन्य दीर्घकालीन दायित्व)",
  SHARE_CAPITAL: "Share Capital (शेयर पूँजी)",
  RETAINED_EARNINGS: "Retained Earnings (संचित नाफा / जगेडा कोष)",
  DRAWINGS: "Owner Drawings (निजी खर्च/निकासी)",
  OTHER_EQUITY: "Other Equity (अन्य पूँजी)",
  OPERATING_REVENUE: "Operating Sales Revenue (बिक्री आम्दानी)",
  SALES_DISCOUNT: "Sales Discount Allowed (बिक्री छुट)",
  SALES_RETURN: "Sales Return (बिक्री फिर्ता)",
  NON_OPERATING_REVENUE: "Other Income / Non-Operating (अन्य आम्दानी)",
  COST_OF_GOODS_SOLD: "Cost of Goods Sold - COGS (बिक्री भएको मालको लागत)",
  OPERATING_EXPENSE: "Operating Expense (सञ्चालन खर्च)",
  PAYROLL_EXPENSE: "Salaries & Wages Expense (तलब तथा ज्याला खर्च)",
  DEPRECIATION_EXPENSE: "Depreciation Expense (ह्रासकट्टी खर्च)",
  FINANCIAL_EXPENSE: "Finance & Interest Expense (बैंक तथा ब्याज खर्च)",
  TAX_EXPENSE: "Income Tax Expense (आयकर खर्च)",
  OTHER_EXPENSE: "Other Non-Operating Expense (अन्य खर्च)",
};

export interface AccountGroupNode {
  id: number;
  code: string;
  name: string;
  nameNepali?: string | null;
  rootType: AccountRootType;
  parentId?: number | null;
  level: number;
  description?: string | null;
  isSystemGroup: boolean;
  isActive: boolean;
  children: AccountGroupNode[];
  accounts: AccountItem[];
}

export interface AccountItem {
  id: number;
  code: string;
  name: string;
  nameNepali?: string | null;
  groupId?: number;
  accountGroupId?: number;
  groupName?: string | null;
  accountGroupName?: string | null;
  rootType: AccountRootType;
  classification?: AccountClassification | null;
  isBankOrCash?: boolean;
  currency: string;
  isBankAccount?: boolean;
  isCashAccount?: boolean;
  isSystemAccount: boolean;
  isActive: boolean;
  openingBalanceDebit?: number;
  openingBalanceCredit?: number;
  currentBalance?: number;
}

export interface CreateAccountGroupRequest {
  code: string;
  name: string;
  nameNepali?: string;
  rootType: AccountRootType;
  parentId?: number | null;
  description?: string;
}

export interface CreateAccountRequest {
  code: string;
  name: string;
  nameNepali?: string;
  groupId: number;
  accountGroupId?: number;
  classification?: AccountClassification | null;
  currency?: string;
  isBankAccount?: boolean;
  isCashAccount?: boolean;
  isBankOrCash?: boolean;
  openingBalanceDebit?: number;
  openingBalanceCredit?: number;
}

export interface UpdateAccountRequest {
  name: string;
  nameNepali?: string;
  classification?: AccountClassification | null;
  isBankAccount?: boolean;
  isCashAccount?: boolean;
  isActive?: boolean;
}

// -------------------------------------------------------------
// Journal Voucher Types
// -------------------------------------------------------------

export const VOUCHER_TYPES = [
  "JOURNAL",
  "PAYMENT",
  "RECEIPT",
  "CONTRA",
] as const;
export type JournalVoucherType = (typeof VOUCHER_TYPES)[number];

export const VOUCHER_TYPE_LABELS: Record<JournalVoucherType, string> = {
  JOURNAL: "गोश्वारा भौचर (Journal Voucher)",
  PAYMENT: "खर्च/भुक्तानी भौचर (Payment Voucher)",
  RECEIPT: "आम्दानी/रसिद भौचर (Receipt Voucher)",
  CONTRA: "बैंक/नगद भौचर (Contra Voucher)",
};

export const VOUCHER_STATUSES = ["DRAFT", "POSTED", "CANCELLED"] as const;
export type JournalVoucherStatus = (typeof VOUCHER_STATUSES)[number];

export const VOUCHER_STATUS_LABELS: Record<JournalVoucherStatus, string> = {
  DRAFT: "Draft",
  POSTED: "Posted",
  CANCELLED: "Cancelled",
};

export const SUBLEDGER_TYPES = [
  "NONE",
  "CUSTOMER",
  "SUPPLIER",
  "BANK",
] as const;
export type SubledgerType = (typeof SUBLEDGER_TYPES)[number];

export interface JournalVoucherLine {
  id?: number;
  lineNumber: number;
  accountId: number;
  accountCode?: string;
  accountName?: string;
  debitAmount: number;
  creditAmount: number;
  subledgerType: SubledgerType;
  subledgerId?: number | null;
  narration: string;
  referenceNo?: string | null;
}

export interface JournalVoucher {
  id: number;
  voucherNumber: string;
  voucherType: JournalVoucherType;
  voucherDate: string;
  voucherDateNp: string;
  fiscalYearId?: number;
  branchId?: number;
  status: JournalVoucherStatus;
  totalDebit: number;
  totalCredit: number;
  narration: string;
  referenceNumber?: string;
  sourceModule?: string;
  sourceReference?: string;
  isAutoGenerated: boolean;
  postedAt?: string;
  cancelledAt?: string;
  cancellationReason?: string;
  lines: JournalVoucherLine[];
  createdAt?: string;
}

export interface CreateJournalVoucherRequest {
  voucherType: JournalVoucherType;
  voucherDate: string;
  fiscalYearId?: number;
  branchId?: number;
  narration: string;
  referenceNumber?: string;
  sourceReference?: string;
  lines: {
    accountId: number;
    debitAmount: number;
    creditAmount: number;
    subledgerType?: SubledgerType;
    subledgerId?: number | null;
    narration: string;
    referenceNo?: string | null;
  }[];
}

export interface GetVouchersParams {
  page?: number;
  size?: number;
  sort?: string;
  status?: JournalVoucherStatus;
  voucherType?: JournalVoucherType;
  fromDate?: string;
  toDate?: string;
}

// -------------------------------------------------------------
// General Ledger Types
// -------------------------------------------------------------

export interface GeneralLedgerLine {
  voucherId: number;
  voucherNumber: string;
  voucherType: string;
  voucherDate: string;
  voucherDateNp: string;
  referenceNo?: string | null;
  narration: string;
  debitAmount: number;
  creditAmount: number;
  runningBalance: number;
  subledgerType?: string;
  subledgerId?: number | null;
}

export interface GeneralLedgerReport {
  accountId: number;
  accountCode: string;
  accountName: string;
  accountNameNepali?: string | null;
  rootType: AccountRootType;
  fromDate: string;
  toDate: string;
  openingBalance: number;
  totalDebit: number;
  totalCredit: number;
  closingBalance: number;
  entries: GeneralLedgerLine[];
}

export interface GetLedgerParams {
  accountId: number;
  fromDate: string;
  toDate: string;
  subledgerType?: SubledgerType;
  subledgerId?: number;
}

// -------------------------------------------------------------
// Financial Statements Types
// -------------------------------------------------------------

export interface TrialBalanceLine {
  accountId: number;
  accountCode: string;
  accountName: string;
  accountNameNepali?: string | null;
  rootType: AccountRootType;
  accountGroupName: string;
  debitAmount: number;
  creditAmount: number;
}

export interface TrialBalanceReport {
  branchId?: number | null;
  asOfDate: string;
  lines: TrialBalanceLine[];
  totalDebit: number;
  totalCredit: number;
  isBalanced: boolean;
}

export interface ProfitLossLine {
  accountCode: string;
  accountName: string;
  accountNameNepali?: string | null;
  groupName?: string;
  accountGroupName?: string;
  amount: number;
}

export interface ProfitLossReport {
  branchId?: number | null;
  fromDate: string;
  toDate: string;
  revenueLines: ProfitLossLine[];
  cogsLines: ProfitLossLine[];
  expenseLines: ProfitLossLine[];
  totalRevenue: number;
  totalCogs: number;
  totalOperatingExpenses: number;
  grossProfit: number;
  netOperatingIncome: number;
  netProfitOrLoss: number;
}

export interface BalanceSheetSection {
  groupName?: string;
  accountGroupName?: string;
  accounts: {
    accountCode: string;
    accountName: string;
    accountNameNepali?: string | null;
    balance: number;
  }[];
  groupTotal: number;
}

export interface BalanceSheetReport {
  branchId?: number | null;
  asOfDate: string;
  assetSections: BalanceSheetSection[];
  totalAssets: number;
  liabilitySections: BalanceSheetSection[];
  totalLiabilities: number;
  equitySections: BalanceSheetSection[];
  totalEquity: number;
  currentPeriodProfit: number;
  totalLiabilitiesAndEquity: number;
  isBalanced: boolean;
}

export interface CashFlowLine {
  description: string;
  descriptionNepali?: string | null;
  amount: number;
  flowType: "INFLOW" | "OUTFLOW";
}

export interface CashFlowSection {
  title: string;
  titleNepali?: string | null;
  totalAmount: number;
  lines: CashFlowLine[];
}

export interface CashAccountBreakdown {
  accountId: number;
  accountCode: string;
  accountName: string;
  accountNameNepali?: string | null;
  openingBalance: number;
  totalInflow: number;
  totalOutflow: number;
  closingBalance: number;
}

export interface CashFlowStatementReport {
  branchId?: number | null;
  fromDate: string;
  toDate: string;
  fromDateNepali?: string | null;
  toDateNepali?: string | null;
  netOperatingCashFlow: number;
  netInvestingCashFlow: number;
  netFinancingCashFlow: number;
  netCashFlow: number;
  openingCashBalance: number;
  closingCashBalance: number;
  isReconciled: boolean;
  operatingActivities: CashFlowSection;
  investingActivities: CashFlowSection;
  financingActivities: CashFlowSection;
  cashAccounts: CashAccountBreakdown[];
}

// -------------------------------------------------------------
// Company Finance Config Types
// -------------------------------------------------------------

export interface CompanyFinanceConfig {
  id: number;
  companyId: number;
  defaultCashAccountId?: number | null;
  defaultCashAccountName?: string | null;
  defaultBankAccountId?: number | null;
  defaultBankAccountName?: string | null;
  defaultReceivableAccountId?: number | null;
  defaultReceivableAccountName?: string | null;
  defaultPayableAccountId?: number | null;
  defaultPayableAccountName?: string | null;
  defaultSalesAccountId?: number | null;
  defaultSalesAccountName?: string | null;
  defaultCogsAccountId?: number | null;
  defaultCogsAccountName?: string | null;
  defaultInventoryAccountId?: number | null;
  defaultInventoryAccountName?: string | null;
  defaultVatOutputAccountId?: number | null;
  defaultVatOutputAccountName?: string | null;
  defaultVatInputAccountId?: number | null;
  defaultVatInputAccountName?: string | null;
  defaultRetainedEarningsAccountId?: number | null;
  defaultRetainedEarningsAccountName?: string | null;
  defaultTdsPayableAccountId?: number | null;
  defaultTdsPayableAccountName?: string | null;
  defaultCustomerAdvanceAccountId?: number | null;
  defaultCustomerAdvanceAccountName?: string | null;
  autoPostSalesInvoices: boolean;
  autoPostCustomerReceipts: boolean;
  autoPostSupplierPayments: boolean;
  autoPostPosSales: boolean;
  autoPostStockAdjustments: boolean;
  autoPostPurchaseInvoices?: boolean;
}

export interface UpdateFinanceConfigRequest {
  defaultCashAccountId?: number | null;
  defaultBankAccountId?: number | null;
  defaultReceivableAccountId?: number | null;
  defaultPayableAccountId?: number | null;
  defaultSalesAccountId?: number | null;
  defaultCogsAccountId?: number | null;
  defaultInventoryAccountId?: number | null;
  defaultVatOutputAccountId?: number | null;
  defaultVatInputAccountId?: number | null;
  defaultRetainedEarningsAccountId?: number | null;
  defaultTdsPayableAccountId?: number | null;
  defaultCustomerAdvanceAccountId?: number | null;
  autoPostSalesInvoices?: boolean;
  autoPostCustomerReceipts?: boolean;
  autoPostSupplierPayments?: boolean;
  autoPostPosSales?: boolean;
  autoPostStockAdjustments?: boolean;
  autoPostPurchaseInvoices?: boolean;
}

// -------------------------------------------------------------
// RTK Query API Endpoints
// -------------------------------------------------------------

export const financeApi = api.injectEndpoints({
  endpoints: (build) => ({
    // Chart of Accounts
    getCoaTree: build.query<AccountGroupNode[], void>({
      query: () => ({
        url: "/finance/chart-of-accounts/tree",
        method: "GET",
      }),
      providesTags: ["ChartOfAccounts"],
    }),

    getAccountGroups: build.query<AccountGroupNode[], void>({
      query: () => ({
        url: "/finance/chart-of-accounts/groups",
        method: "GET",
      }),
      providesTags: ["ChartOfAccounts"],
    }),

    createAccountGroup: build.mutation<AccountGroupNode, CreateAccountGroupRequest>({
      query: (body) => ({
        url: "/finance/chart-of-accounts/groups",
        method: "POST",
        data: body,
      }),
      invalidatesTags: ["ChartOfAccounts"],
    }),

    getAccounts: build.query<
      AccountItem[],
      { groupId?: number; type?: AccountRootType; search?: string; activeOnly?: boolean } | void
    >({
      query: (params) => ({
        url: "/finance/chart-of-accounts/accounts",
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["ChartOfAccounts"],
    }),

    createAccount: build.mutation<AccountItem, CreateAccountRequest>({
      query: (body) => ({
        url: "/finance/chart-of-accounts/accounts",
        method: "POST",
        data: body,
      }),
      invalidatesTags: ["ChartOfAccounts"],
    }),

    updateAccount: build.mutation<AccountItem, { id: number; body: UpdateAccountRequest }>({
      query: ({ id, body }) => ({
        url: `/finance/chart-of-accounts/accounts/${id}`,
        method: "PUT",
        data: body,
      }),
      invalidatesTags: ["ChartOfAccounts"],
    }),

    seedNepalCoa: build.mutation<{ message: string }, void>({
      query: () => ({
        url: "/finance/chart-of-accounts/seed-nepal-coa",
        method: "POST",
      }),
      invalidatesTags: ["ChartOfAccounts", "FinanceConfig"],
    }),

    // Journal Vouchers
    getJournalVouchers: build.query<PageResponse<JournalVoucher>, GetVouchersParams | void>({
      query: (params) => ({
        url: "/finance/journal-vouchers",
        method: "GET",
        params: params ?? {},
      }),
      providesTags: (result) =>
        result
          ? [
              ...result.content.map(({ id }) => ({ type: "JournalVoucher" as const, id })),
              { type: "JournalVoucher", id: "LIST" },
            ]
          : [{ type: "JournalVoucher", id: "LIST" }],
    }),

    getJournalVoucher: build.query<JournalVoucher, number>({
      query: (id) => ({
        url: `/finance/journal-vouchers/${id}`,
        method: "GET",
      }),
      providesTags: (_r, _e, id) => [{ type: "JournalVoucher", id }],
    }),

    createJournalVoucher: build.mutation<
      JournalVoucher,
      { body: CreateJournalVoucherRequest; postImmediately?: boolean }
    >({
      query: ({ body, postImmediately = false }) => ({
        url: "/finance/journal-vouchers",
        method: "POST",
        data: { ...body, postImmediately },
        params: { postImmediately },
      }),
      invalidatesTags: [
        { type: "JournalVoucher", id: "LIST" },
        "GeneralLedger",
        "FinancialReports",
        "ChartOfAccounts",
      ],
    }),

    postJournalVoucher: build.mutation<JournalVoucher, number>({
      query: (id) => ({
        url: `/finance/journal-vouchers/${id}/post`,
        method: "POST",
      }),
      invalidatesTags: (_r, _e, id) => [
        { type: "JournalVoucher", id },
        { type: "JournalVoucher", id: "LIST" },
        "GeneralLedger",
        "FinancialReports",
        "ChartOfAccounts",
      ],
    }),

    cancelJournalVoucher: build.mutation<JournalVoucher, { id: number; reason: string }>({
      query: ({ id, reason }) => ({
        url: `/finance/journal-vouchers/${id}/cancel`,
        method: "POST",
        data: { reason },
      }),
      invalidatesTags: (_r, _e, { id }) => [
        { type: "JournalVoucher", id },
        { type: "JournalVoucher", id: "LIST" },
        "GeneralLedger",
        "FinancialReports",
        "ChartOfAccounts",
      ],
    }),

    reverseJournalVoucher: build.mutation<
      JournalVoucher,
      { id: number; body: { reversalDate?: string; reason: string } }
    >({
      query: ({ id, body }) => ({
        url: `/finance/journal-vouchers/${id}/reverse`,
        method: "POST",
        data: body,
      }),
      invalidatesTags: [
        { type: "JournalVoucher", id: "LIST" },
        "GeneralLedger",
        "FinancialReports",
        "ChartOfAccounts",
      ],
    }),

    // General Ledger
    getGeneralLedger: build.query<GeneralLedgerReport, GetLedgerParams>({
      query: (params) => ({
        url: "/finance/ledger",
        method: "GET",
        params,
      }),
      providesTags: ["GeneralLedger"],
    }),

    // Financial Reports
    getTrialBalance: build.query<TrialBalanceReport, { companyId: number; fiscalYearId: number; asOfDate: string; branchId?: number; consolidated?: boolean }>({
      query: (params) => ({ url: "/finance/reports/trial-balance", method: "GET", params }),
      providesTags: ["FinancialReports"],
    }),

    getProfitLoss: build.query<
      ProfitLossReport,
      { companyId: number; fiscalYearId: number; fromDate: string; toDate: string; branchId?: number; consolidated?: boolean }
    >({
      query: (params) => ({ url: "/finance/reports/profit-loss", method: "GET", params }),
      providesTags: ["FinancialReports"],
    }),

    getBalanceSheet: build.query<BalanceSheetReport, { companyId: number; fiscalYearId: number; asOfDate: string; branchId?: number; consolidated?: boolean }>({
      query: (params) => ({ url: "/finance/reports/balance-sheet", method: "GET", params }),
      providesTags: ["FinancialReports"],
    }),

    getCashFlowStatement: build.query<
      CashFlowStatementReport,
      { companyId: number; fiscalYearId: number; fromDate: string; toDate: string; branchId?: number; consolidated?: boolean }
    >({
      query: (params) => ({ url: "/finance/reports/cash-flow", method: "GET", params }),
      providesTags: ["FinancialReports"],
    }),

    // Finance Config
    getFinanceConfig: build.query<CompanyFinanceConfig, void>({
      query: () => ({
        url: "/finance/config",
        method: "GET",
      }),
      providesTags: ["FinanceConfig"],
    }),

    updateFinanceConfig: build.mutation<CompanyFinanceConfig, UpdateFinanceConfigRequest>({
      query: (body) => ({
        url: "/finance/config",
        method: "PUT",
        data: body,
      }),
      invalidatesTags: ["FinanceConfig"],
    }),
  }),
});

export const {
  useGetCoaTreeQuery,
  useGetAccountGroupsQuery,
  useCreateAccountGroupMutation,
  useGetAccountsQuery,
  useCreateAccountMutation,
  useUpdateAccountMutation,
  useSeedNepalCoaMutation,
  useGetJournalVouchersQuery,
  useGetJournalVoucherQuery,
  useCreateJournalVoucherMutation,
  usePostJournalVoucherMutation,
  useCancelJournalVoucherMutation,
  useReverseJournalVoucherMutation,
  useGetGeneralLedgerQuery,
  useGetTrialBalanceQuery,
  useGetProfitLossQuery,
  useGetBalanceSheetQuery,
  useGetCashFlowStatementQuery,
  useGetFinanceConfigQuery,
  useUpdateFinanceConfigMutation,
} = financeApi;

