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
  }),
});

export const {
  useGetSalesBookQuery,
  useGetCreditNotesQuery,
  useGetPurchaseBookQuery,
  useGetVatReturnQuery,
} = reportApi;

