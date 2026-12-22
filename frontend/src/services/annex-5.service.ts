import { api } from "./api";

export interface SalesBookRow {
  id: number;
  invoiceNumber: string;
  invoiceDate: string;
  invoiceDateNp: string;
  customerName: string;
  customerPan: string;
  taxableAmount: number;
  exemptAmount: number;
  zeroRatedAmount: number;
  vatAmount: number;
  totalAmount: number;
  source: string; // "WHOLESALE" or "POS"
  status: string;
  branchId: number | null;
}

export interface Annex5SalesBookResponse {
  companyName: string;
  companyPan: string;
  fiscalYearCode: string;
  nepaliMonth: number;
  nepaliMonthName: string;
  fromDateNp: string | null;
  toDateNp: string | null;
  entries: SalesBookRow[];
  totalTaxableAmount: number;
  totalExemptAmount: number;
  totalZeroRatedAmount: number;
  totalVatAmount: number;
  grandTotalAmount: number;
  totalRecords: number;
}

export interface GetAnnex5Params {
  companyId?: number;
  fiscalYearId?: number;
  nepaliMonth?: number;
  branchId?: number;
  includeAllBranches?: boolean;
}

const BASE_URL = "/reports/vat/annex-5";

export const annex5Api = api.injectEndpoints({
  endpoints: (build) => ({
    getAnnex5SalesBook: build.query<Annex5SalesBookResponse, GetAnnex5Params | void>({
      query: (params) => ({
        url: BASE_URL,
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["SalesBook", "VatReturn"],
    }),
  }),
});

export const { useGetAnnex5SalesBookQuery } = annex5Api;

