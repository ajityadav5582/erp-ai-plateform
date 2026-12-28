import { api } from "./api";

export interface AgedInvoiceItem {
  invoiceId: number;
  invoiceNumber: string;
  invoiceDate: string;
  invoiceDateNp: string;
  dueDate: string | null;
  daysOverdue: number;
  totalAmount: number;
  paidAmount: number;
  balanceAmount: number;
  agingBucket: string;
}

export interface CustomerAgingRow {
  customerId: number | null;
  customerCode: string;
  customerName: string;
  customerPan: string;
  phone: string;
  currentAmount: number;
  days1To30: number;
  days31To60: number;
  days61To90: number;
  daysOver90: number;
  totalOutstanding: number;
  invoices: AgedInvoiceItem[];
}

export interface AgedReceivablesResponse {
  companyName: string;
  companyPan: string;
  asOfDate: string;
  asOfDateNp: string;
  totalCurrent: number;
  totalDays1To30: number;
  totalDays31To60: number;
  totalDays61To90: number;
  totalDaysOver90: number;
  grandTotalOutstanding: number;
  customers: CustomerAgingRow[];
}

export interface AgedBillItem {
  invoiceId: number;
  invoiceNumber: string;
  invoiceDate: string;
  dueDate: string | null;
  daysOverdue: number;
  totalAmount: number;
  paidAmount: number;
  balanceAmount: number;
  agingBucket: string;
  over180Days?: boolean;
}

export interface SupplierAgingRow {
  supplierId: number | null;
  supplierCode: string;
  supplierName: string;
  supplierTaxId: string;
  currentAmount: number;
  days1To30: number;
  days31To60: number;
  days61To90: number;
  daysOver90: number;
  days91To180?: number;
  over180Amount?: number;
  over180BillCount?: number;
  totalOutstanding: number;
  bills: AgedBillItem[];
}

export interface AgedPayablesResponse {
  companyName: string;
  companyPan: string;
  asOfDate: string;
  asOfDateNp: string;
  totalCurrent: number;
  totalDays1To30: number;
  totalDays31To60: number;
  totalDays61To90: number;
  totalDaysOver90: number;
  totalDays91To180?: number;
  totalOver180Days?: number;
  over180BillCount?: number;
  grandTotalOutstanding: number;
  suppliers: SupplierAgingRow[];
}

export interface GetAgingParams {
  companyId?: number;
  asOfDate?: string;
  branchId?: number;
  includeAllBranches?: boolean;
}

export const agingReportsApi = api.injectEndpoints({
  endpoints: (build) => ({
    getAgedReceivables: build.query<AgedReceivablesResponse, GetAgingParams | void>({
      query: (params) => ({
        url: "/reports/aging/receivables",
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["FinancialReports", "Aging"],
    }),

    getAgedPayables: build.query<AgedPayablesResponse, GetAgingParams | void>({
      query: (params) => ({
        url: "/reports/aging/payables",
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["FinancialReports"],
    }),
  }),
});

export const { useGetAgedReceivablesQuery, useGetAgedPayablesQuery } = agingReportsApi;

