import { api } from "./api";

export interface CreditNoteRow {
  id: number;
  creditNoteNumber: string;
  returnDate: string;
  returnDateNp: string;
  originalInvoiceNumber: string;
  customerName: string;
  customerPan: string;
  itemDescription: string;
  uomCode: string;
  returnQuantity: number;
  taxableAmount: number;
  exemptAmount: number;
  vatAmount: number;
  totalAmount: number;
  reason: string;
  status: string;
  source: string;
}

export interface Annex9CreditNoteResponse {
  companyName: string;
  companyPan: string;
  fiscalYearCode: string;
  nepaliMonth: number;
  nepaliMonthName: string;
  fromDateNp: string | null;
  toDateNp: string | null;
  entries: CreditNoteRow[];
  totalTaxableAmount: number;
  totalExemptAmount: number;
  totalVatAmount: number;
  grandTotalAmount: number;
  totalRecords: number;
}

export interface GetAnnex9Params {
  companyId?: number;
  fiscalYearId?: number;
  nepaliMonth?: number;
}

const BASE_URL = "/reports/vat/annex-9";

export const annex9Api = api.injectEndpoints({
  endpoints: (build) => ({
    getAnnex9CreditNotes: build.query<Annex9CreditNoteResponse, GetAnnex9Params | void>({
      query: (params) => ({
        url: BASE_URL,
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["SalesReturn", "VatReturn"],
    }),
  }),
});

export const { useGetAnnex9CreditNotesQuery } = annex9Api;

