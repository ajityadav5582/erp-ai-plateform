import { api } from "./api";

export interface DebitNoteRow {
  id: number;
  debitNoteNumber: string;
  returnDate: string;
  returnDateNp: string;
  originalInvoiceNumber: string;
  supplierName: string;
  supplierPan: string;
  itemDescription: string;
  uomCode: string;
  returnQuantity: number;
  taxableAmount: number;
  exemptAmount: number;
  vatAmount: number;
  totalAmount: number;
  reason: string;
  status: string;
}

export interface Annex7DebitNoteResponse {
  companyName: string;
  companyPan: string;
  fiscalYearCode: string;
  nepaliMonth: number;
  nepaliMonthName: string;
  fromDateNp: string | null;
  toDateNp: string | null;
  entries: DebitNoteRow[];
  totalTaxableAmount: number;
  totalExemptAmount: number;
  totalVatAmount: number;
  grandTotalAmount: number;
  totalRecords: number;
}

export interface GetAnnex7Params {
  companyId?: number;
  fiscalYearId?: number;
  nepaliMonth?: number;
}

const BASE_URL = "/reports/vat/annex-7";

export const annex7Api = api.injectEndpoints({
  endpoints: (build) => ({
    getAnnex7DebitNotes: build.query<Annex7DebitNoteResponse, GetAnnex7Params | void>({
      query: (params) => ({
        url: BASE_URL,
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["PurchaseReturn", "VatReturn"],
    }),
  }),
});

export const { useGetAnnex7DebitNotesQuery } = annex7Api;

