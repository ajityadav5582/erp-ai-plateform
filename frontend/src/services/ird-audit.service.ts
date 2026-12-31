import { api } from "./api";
import { downloadBackendExport } from "@/lib/export-utils";

export interface OneLakhPartyRow {
  partyKey: string;
  partyType: "CUSTOMER" | "SUPPLIER" | "BOTH" | string;
  customerId: number | null;
  supplierId: number | null;
  partyName: string;
  partyCode: string;
  panNumber: string;
  missingPan: boolean;
  address: string;
  phone: string;
  email: string;
  netTaxableSales: number;
  salesVat: number;
  grossSales: number;
  cashSales: number;
  creditSales: number;
  salesReturns: number;
  netTaxablePurchases: number;
  purchaseVat: number;
  grossPurchases: number;
  cashPurchases: number;
  creditPurchases: number;
  purchaseReturns: number;
  totalNetActivity: number;
  totalGrossActivity: number;
}

export interface OneLakhPartiesResponse {
  companyName: string;
  companyLegalName: string;
  companyPan: string;
  companyAddress: string;
  fiscalYearId: number | null;
  fiscalYearCode: string;
  periodStartAd: string | null;
  periodEndAd: string | null;
  periodStartBs: string;
  periodEndBs: string;
  threshold: number;
  partyTypeFilter: string;
  missingPanCount: number;
  entries: OneLakhPartyRow[];
  totalNetSales: number;
  totalGrossSales: number;
  totalNetPurchases: number;
  totalGrossPurchases: number;
  totalNetActivity: number;
  totalRecords: number;
}

export interface Annexure13Row {
  sn: number;
  partyKey: string;
  partyType: string;
  customerId: number | null;
  supplierId: number | null;
  partyName: string;
  panNumber: string;
  missingPan: boolean;
  openingBalance: number;
  openingBalanceSide: "DR" | "CR" | string;
  netTaxableSales: number;
  salesVat: number;
  grossSales: number;
  cashSales: number;
  creditSales: number;
  netTaxablePurchases: number;
  purchaseVat: number;
  grossPurchases: number;
  cashPurchases: number;
  creditPurchases: number;
  closingBalance: number;
  closingBalanceSide: "DR" | "CR" | string;
}

export interface WalkInPosSummary {
  transactionCount: number;
  netTaxableSales: number;
  salesVat: number;
  grossSales: number;
  cashSales: number;
  creditSales: number;
}

export interface Annexure13Response {
  companyName: string;
  companyLegalName: string;
  companyPan: string;
  companyAddress: string;
  fiscalYearId: number | null;
  fiscalYearCode: string;
  periodStartAd: string | null;
  periodEndAd: string | null;
  periodStartBs: string;
  periodEndBs: string;
  missingPanCount: number;
  entries: Annexure13Row[];
  walkInPosSummary: WalkInPosSummary;
  totalOpeningSigned: number;
  totalNetSales: number;
  totalSalesVat: number;
  totalGrossSales: number;
  totalNetPurchases: number;
  totalPurchaseVat: number;
  totalGrossPurchases: number;
  totalClosingSigned: number;
  totalRecords: number;
}

export interface BalanceConfirmationResponse {
  companyName: string;
  companyLegalName: string;
  companyPan: string;
  companyAddress: string;
  companyPhone: string;
  companyEmail: string;
  fiscalYearId: number | null;
  fiscalYearCode: string;
  periodStartAd: string | null;
  periodEndAd: string | null;
  periodStartBs: string;
  periodEndBs: string;
  asOfDateAd: string | null;
  asOfDateBs: string;
  partyType: "CUSTOMER" | "SUPPLIER" | string;
  partyId: number;
  partyCode: string;
  partyName: string;
  partyPan: string;
  missingPan: boolean;
  partyAddress: string;
  partyPhone: string;
  partyEmail: string;
  openingBalance: number;
  openingSide: string;
  periodDebit: number;
  periodCredit: number;
  closingBalance: number;
  closingSide: string;
  invoiceCount: number;
  totalInvoicedAmount: number;
  totalReturnedAmount: number;
  totalSettledAmount: number;
  outstandingInvoiceBalance: number;
}

export interface PartyOptionDto {
  partyType: "CUSTOMER" | "SUPPLIER" | string;
  partyId: number;
  partyCode: string;
  partyName: string;
  panNumber: string;
  missingPan: boolean;
  active: boolean;
}

export type IrdAuditScopeParams = {
  fiscalYearId?: number;
  branchId?: number;
  includeAllBranches?: boolean;
};

export type OneLakhPartiesParams = IrdAuditScopeParams & {
  threshold?: number;
  partyType?: "ALL" | "CUSTOMER" | "SUPPLIER";
};

export type BalanceConfirmationParams = IrdAuditScopeParams & {
  partyType: "CUSTOMER" | "SUPPLIER";
  partyId: number;
};

const BASE_URL = "/reports/tax/ird-audit";

export const irdAuditApi = api.injectEndpoints({
  endpoints: (build) => ({
    getOneLakhParties: build.query<OneLakhPartiesResponse, OneLakhPartiesParams | void>({
      query: (params) => ({
        url: `${BASE_URL}/one-lakh-parties`,
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["SalesBook", "PurchaseBook", "CreditNotes"],
    }),
    getAnnexure13: build.query<Annexure13Response, IrdAuditScopeParams | void>({
      query: (params) => ({
        url: `${BASE_URL}/annexure-13`,
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["SalesBook", "PurchaseBook", "CreditNotes"],
    }),
    getBalanceConfirmation: build.query<BalanceConfirmationResponse, BalanceConfirmationParams>({
      query: (params) => ({
        url: `${BASE_URL}/balance-confirmation`,
        method: "GET",
        params,
      }),
      providesTags: ["Customer", "Supplier", "JournalVoucher"],
    }),
    getIrdAuditParties: build.query<PartyOptionDto[], { partyType?: string } | void>({
      query: (params) => ({
        url: `${BASE_URL}/parties`,
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["Customer", "Supplier"],
    }),
  }),
});

export const {
  useGetOneLakhPartiesQuery,
  useGetAnnexure13Query,
  useGetBalanceConfirmationQuery,
  useGetIrdAuditPartiesQuery,
} = irdAuditApi;

export async function exportOneLakhPartiesExcel(params: OneLakhPartiesParams): Promise<void> {
  await downloadBackendExport({
    url: `${BASE_URL}/one-lakh-parties/export/excel`,
    params,
    fallbackFilename: `one-lakh-above-parties-${params.fiscalYearId ?? "all"}.xlsx`,
  });
}

export async function exportAnnexure13Excel(params: IrdAuditScopeParams): Promise<void> {
  await downloadBackendExport({
    url: `${BASE_URL}/annexure-13/export/excel`,
    params,
    fallbackFilename: `annexure-13-${params.fiscalYearId ?? "all"}.xlsx`,
  });
}

export async function exportAnnexure13Csv(params: IrdAuditScopeParams): Promise<void> {
  await downloadBackendExport({
    url: `${BASE_URL}/annexure-13/export/csv`,
    params,
    fallbackFilename: `annexure-13-${params.fiscalYearId ?? "all"}.csv`,
  });
}

export async function exportBalanceConfirmationPdf(params: BalanceConfirmationParams): Promise<void> {
  await downloadBackendExport({
    url: `${BASE_URL}/balance-confirmation/export/pdf`,
    params,
    fallbackFilename: `balance-confirmation-${params.partyType.toLowerCase()}-${params.partyId}.pdf`,
  });
}

export async function exportBulkBalanceConfirmationsPdf(
  params: IrdAuditScopeParams & { partyType?: "ALL" | "CUSTOMER" | "SUPPLIER" }
): Promise<void> {
  await downloadBackendExport({
    url: `${BASE_URL}/balance-confirmation/bulk/pdf`,
    params,
    fallbackFilename: `balance-confirmations-bulk-${params.fiscalYearId ?? "all"}.pdf`,
  });
}
