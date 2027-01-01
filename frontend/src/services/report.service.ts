import { api } from "./api";

/**
 * =============================================================================
 * Sales Book (Annex 5 - बिक्री खाता)
 * =============================================================================
 */
export interface SalesBookRow {
  dateBs: string;
  dateAd: string;
  billNumber: string;
  buyerName: string;
  buyerPan: string;
  totalSales: number;
  exemptSales: number;
  zeroRatedSales: number;
  taxableSales: number;
  vatAmount: number;
  status: string;
}

export interface GetSalesBookParams {
  companyId: number;
  fiscalYearId?: number;
  branchId?: number;
  includeAllBranches?: boolean;
}

/**
 * =============================================================================
 * Credit Notes Register (Annex 6 - क्रेडिट नोट दर्ता)
 * =============================================================================
 */
export interface CreditNoteRow {
  returnDateBs: string;
  creditNoteNumber: string;
  originalInvoiceNumber: string;
  buyerName: string;
  buyerPan: string;
  returnAmount: number;
  taxableReturnAmount: number;
  vatDeducted: number;
  reason: string;
  cbmsStatus: string;
}

export interface GetCreditNotesParams {
  companyId: number;
  fiscalYearId?: number;
  branchId?: number;
  includeAllBranches?: boolean;
}

/**
 * =============================================================================
 * Purchase Book (Annex 7 - खरिद खाता)
 * =============================================================================
 */
export interface PurchaseBookRow {
  mitiBs: string;
  dateAd: string;
  invoiceNumber: string;
  customDeclarationNumber: string | null;
  supplierName: string;
  supplierPan: string;
  totalPurchaseAmount: number;
  exemptPurchaseAmount: number;
  taxablePurchaseAmount: number;
  inputVatAmount: number;
  importTaxableAmount: number;
  importVatAmount: number;
  capitalAsset: boolean;
}

export interface PurchaseBookTotals {
  totalPurchaseAmount: number;
  exemptPurchaseAmount: number;
  taxablePurchaseAmount: number;
  inputVatAmount: number;
  importTaxableAmount: number;
  importVatAmount: number;
}

export interface PurchaseBookResponse {
  rows: PurchaseBookRow[];
  totals: PurchaseBookTotals;
  page: number;
  size: number;
  totalElements: number;
}

export interface GetPurchaseBookParams {
  companyId?: number;
  fiscalYearId?: number;
  startDateNp?: string;
  endDateNp?: string;
  supplierId?: number;
  branchId?: number;
  includeAllBranches?: boolean;
  page?: number;
  size?: number;
}

/**
 * =============================================================================
 * VAT Return (Annex 10 - मूल्य अभिवृद्धि कर विवरण)
 * =============================================================================
 */
export interface VatReturnResponse {
  companyId: number;
  fiscalYearId: number;
  nepaliMonth: number;
  totalSales: number;
  taxExemptSales: number;
  zeroRatedExports: number;
  taxableSales: number;
  outputVatCollected: number;
  lessSalesReturnVat: number;
  netOutputVatPayable: number;
  totalLocalPurchases: number;
  taxExemptPurchases: number;
  taxableLocalPurchases: number;
  importPurchasesTaxable: number;
  importPurchasesTotal?: number;
  capitalGoodsPurchases: number;
  totalEligibleInputVat: number;
  lessPurchaseReturnVat: number;
  netEligibleInputVat: number;
  previousMonthCreditBroughtForward: number;
  netVatPayableToGoN: number;
  netVatCarriedForward: number;
}

export interface GetVatReturnParams {
  companyId?: number;
  fiscalYearId?: number;
  nepaliMonth: number;
  branchId?: number;
  includeAllBranches?: boolean;
}

export interface VatReturnFilingRecord {
  id: number;
  companyId: number;
  fiscalYearId: number;
  bsYear: number;
  bsMonth: number;
  bsMonthName: string;
  periodStartDate: string;
  periodEndDate: string;
  submissionNumber: string;
  filedDate: string;
  outputVat: number;
  inputVat: number;
  netVatPayable: number;
  notes?: string | null;
  filedBy?: number | null;
  createdAt: string;
  updatedAt: string;
  companyBooksLockDate?: string | null;
}

export interface RecordVatReturnRequest {
  fiscalYearId?: number;
  bsYear: number;
  bsMonth: number;
  submissionNumber: string;
  filedDate: string;
  outputVat: number;
  inputVat: number;
  netVatPayable?: number;
  notes?: string;
}

/**
 * =============================================================================
 * VAT Summary by BS Month (IRD Fiscal Rollup)
 * =============================================================================
 */
export interface VatMonthlySummaryRow {
  monthBs: string;
  nepaliYear: number;
  nepaliMonth: number;
  monthOrder: number;
  startDateAd: string;
  endDateAd: string;
  totalSales: number;
  taxableSales: number;
  outputVat: number;
  totalPurchases: number;
  taxablePurchases: number;
  inputVat: number;
  netVatPayable: number;
}

export interface VatSummaryTotals {
  totalSales: number;
  taxableSales: number;
  outputVat: number;
  totalPurchases: number;
  taxablePurchases: number;
  inputVat: number;
  netVatPayable: number;
}

export interface VatSummaryReportResponse {
  companyId: number;
  companyName: string;
  panNumber: string;
  fiscalYearId: number;
  fiscalYearCode: string;
  periodRangeBs: string;
  branchId?: number | null;
  months: VatMonthlySummaryRow[];
  totals: VatSummaryTotals;
}

export interface GetVatSummaryParams {
  fiscalYearId?: number;
  branchId?: number;
  includeAllBranches?: boolean;
}

/**
 * =============================================================================
 * Self-Release Excise Duty Return & Registers (Schedule 4ग / 4घ / 4ङ)
 * =============================================================================
 */
export interface ExciseReturnWorksheet {
  companyId: number;
  companyName: string;
  panNumber: string;
  exciseEnabled: boolean;
  exciseLicenseNo: string | null;
  bsYear: number;
  bsMonth: number;
  nepaliMonthName: string;
  periodStartDate: string;
  periodEndDate: string;
  excisableSalesValue: number;
  outputExciseDebit: number;
  exportSalesValue: number;
  excisePurchaseValue: number;
  inputExciseCredit: number;
  capitalizedExciseAmount: number;
  creditBroughtForward: number;
  totalAvailableCredit: number;
  netExcisePayable: number;
  creditCarriedForward: number;
}

export interface ExciseSalesRegisterRow {
  invoiceId: number;
  invoiceNumber: string;
  invoiceDateAd: string;
  invoiceDateNp: string;
  buyerName: string;
  buyerPan: string;
  exportSale: boolean;
  excisableValue: number;
  exportValue: number;
  exciseAmount: number;
  vatAmount: number;
  totalAmount: number;
}

export interface ExciseSalesRegister {
  bsYear: number;
  bsMonth: number;
  nepaliMonthName: string;
  periodStartDate: string;
  periodEndDate: string;
  totalExcisableValue: number;
  totalExportValue: number;
  totalExciseDebit: number;
  totalVatAmount: number;
  grandTotal: number;
  rows: ExciseSalesRegisterRow[];
}

export interface ExcisePurchaseRegisterRow {
  invoiceId: number;
  invoiceNumber: string;
  invoiceDateAd: string;
  invoiceDateNp: string;
  supplierName: string;
  supplierPan: string;
  itemCode: string;
  itemName: string;
  purchaseValue: number;
  exciseAmount: number;
  claimBack: boolean;
  claimableExciseCredit: number;
  capitalizedExcise: number;
}

export interface ExcisePurchaseRegister {
  bsYear: number;
  bsMonth: number;
  nepaliMonthName: string;
  periodStartDate: string;
  periodEndDate: string;
  totalPurchaseValue: number;
  totalExciseAmount: number;
  totalClaimableCredit: number;
  totalCapitalizedExcise: number;
  rows: ExcisePurchaseRegisterRow[];
}

export interface GetExciseReportParams {
  fiscalYearId?: number;
  bsYear?: number;
  bsMonth: number;
  branchId?: number;
  includeAllBranches?: boolean;
}

export const reportApi = api.injectEndpoints({
  endpoints: (build) => ({
    getSalesBook: build.query<SalesBookRow[], GetSalesBookParams>({
      query: (params) => ({
        url: "/pos/reports/sales-book",
        method: "GET",
        params,
      }),
      providesTags: ["SalesBook"],
    }),

    getCreditNotes: build.query<CreditNoteRow[], GetCreditNotesParams>({
      query: (params) => ({
        url: "/pos/reports/credit-notes",
        method: "GET",
        params,
      }),
      providesTags: ["CreditNotes"],
    }),

    getPurchaseBook: build.query<PurchaseBookResponse, GetPurchaseBookParams>({
      query: (params) => ({
        url: "/procurement/reports/purchase-book",
        method: "GET",
        params,
      }),
      providesTags: ["PurchaseBook"],
    }),

    getVatReturn: build.query<VatReturnResponse, GetVatReturnParams>({
      query: (params) => ({
        url: "/reports/vat/annex-10",
        method: "GET",
        params,
      }),
      providesTags: ["VatReturn"],
    }),

    getVatSummary: build.query<VatSummaryReportResponse, GetVatSummaryParams>({
      query: (params) => ({
        url: "/reports/tax/vat-summary",
        method: "GET",
        params,
      }),
      providesTags: ["VatReturn"],
    }),

    getFiledVatReturns: build.query<VatReturnFilingRecord[], { fiscalYearId?: number } | void>({
      query: (params) => ({
        url: "/reports/vat/annex-10/returns",
        method: "GET",
        params: params?.fiscalYearId ? { fiscalYearId: params.fiscalYearId } : undefined,
      }),
      providesTags: ["VatReturn"],
    }),

    recordFiledVatReturn: build.mutation<VatReturnFilingRecord, RecordVatReturnRequest>({
      query: (body) => ({
        url: "/reports/vat/annex-10/returns",
        method: "POST",
        data: body,
      }),
      invalidatesTags: ["VatReturn", "Company", "SalesInvoice"],
    }),

    getExciseWorksheet: build.query<ExciseReturnWorksheet, GetExciseReportParams>({
      query: (params) => ({
        url: "/reports/tax/excise/worksheet",
        method: "GET",
        params,
      }),
    }),

    getExciseSalesRegister: build.query<ExciseSalesRegister, GetExciseReportParams>({
      query: (params) => ({
        url: "/reports/tax/excise/sales-register",
        method: "GET",
        params,
      }),
    }),

    getExcisePurchaseRegister: build.query<ExcisePurchaseRegister, GetExciseReportParams>({
      query: (params) => ({
        url: "/reports/tax/excise/purchase-register",
        method: "GET",
        params,
      }),
    }),
  }),
});

export const {
  useGetSalesBookQuery,
  useGetCreditNotesQuery,
  useGetPurchaseBookQuery,
  useGetVatReturnQuery,
  useGetVatSummaryQuery,
  useGetFiledVatReturnsQuery,
  useRecordFiledVatReturnMutation,
  useGetExciseWorksheetQuery,
  useGetExciseSalesRegisterQuery,
  useGetExcisePurchaseRegisterQuery,
} = reportApi;

