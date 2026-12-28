import { api } from "./api";

export interface PurchaseBookRow {
  id: number;
  invoiceNumber: string;
  invoiceDate: string;
  invoiceDateNp: string;
  supplierName: string;
  supplierPan: string;
  taxableAmount: number;
  exemptAmount: number;
  vatAmount: number;
  totalAmount: number;
  status: string;
  branchId: number | null;
  customsDeclarationNumber?: string | null;
  isImport?: boolean;
}

export interface Annex8PurchaseBookResponse {
  companyName: string;
  companyPan: string;
  fiscalYearCode: string;
  nepaliMonth: number;
  nepaliMonthName: string;
  fromDateNp: string | null;
  toDateNp: string | null;
  entries: PurchaseBookRow[];
  totalTaxableAmount: number;
  totalExemptAmount: number;
  totalVatAmount: number;
  grandTotalAmount: number;
  totalRecords: number;
}

export interface GetAnnex8Params {
  companyId?: number;
  fiscalYearId?: number;
  nepaliMonth?: number;
  branchId?: number;
  includeAllBranches?: boolean;
}

const BASE_URL = "/reports/vat/annex-8";

export const annex8Api = api.injectEndpoints({
  endpoints: (build) => ({
    getAnnex8PurchaseBook: build.query<Annex8PurchaseBookResponse, GetAnnex8Params | void>({
      query: (params) => ({
        url: BASE_URL,
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["PurchaseBook", "VatReturn"],
    }),
  }),
});

export const { useGetAnnex8PurchaseBookQuery } = annex8Api;

