import { api } from "./api";

export interface TdsRegisterRow {
  invoiceId: number;
  invoiceNumber: string;
  invoiceDate: string;
  invoiceDateNp: string;
  supplierId: number;
  supplierCode: string;
  supplierName: string;
  supplierPan: string;
  tdsSection: string;
  tdsRate: number;
  taxableBaseAmount: number;
  vatAmount: number;
  grossAmount: number;
  tdsAmount: number;
  netPayableAmount: number;
  status: string;
}

export interface TdsSectionSummary {
  section: string;
  sectionName: string;
  rate: number;
  totalTaxableBase: number;
  totalTdsAmount: number;
  transactionCount: number;
}

export interface TdsRegisterResponse {
  companyName: string;
  companyPan: string;
  fiscalYearCode: string;
  nepaliMonth: number | null;
  nepaliMonthName: string;
  fromDate: string | null;
  toDate: string | null;
  entries: TdsRegisterRow[];
  totalTaxableBaseAmount: number;
  totalVatAmount: number;
  totalGrossAmount: number;
  totalTdsWithheld: number;
  totalNetPayable: number;
  sectionSummaries: TdsSectionSummary[];
  totalRecords: number;
}

export interface GetTdsRegisterParams {
  companyId?: number;
  fiscalYearId?: number;
  nepaliMonth?: number;
  fromDate?: string;
  toDate?: string;
  supplierId?: number;
  branchId?: number;
  includeAllBranches?: boolean;
}

const BASE_URL = "/reports/tax/tds-register";

export const tdsRegisterApi = api.injectEndpoints({
  endpoints: (build) => ({
    getTdsRegister: build.query<TdsRegisterResponse, GetTdsRegisterParams | void>({
      query: (params) => ({
        url: BASE_URL,
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["PurchaseInvoice", "VatReturn"],
    }),
  }),
});

export const { useGetTdsRegisterQuery } = tdsRegisterApi;

