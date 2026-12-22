import { api } from "./api";
import type { ApiError } from "./api";
import { axiosInstance } from "./http-client";

export interface AuditorBill {
  billNumber: string;
  billDate: string;
  buyerName: string;
  buyerPan: string;
  total: number;
  taxable: number;
  vat: number;
  status: string;
  gap: boolean;
}

export interface AuditorVoid {
  creditNoteNo: string;
  billDate: string;
  originalInvoice: string;
  buyerName: string;
  buyerPan: string;
  returnAmount: number;
  taxable: number;
  vat: number;
  reason: string;
  cancelledAt: string;
}

export interface AuditorAuditLog {
  id: number;
  createdAt: string;
  userName: string;
  actionType: string;
  entityName: string;
  entityId: number;
  details: string;
  ipAddress: string;
}

export interface AuditorCbmsLog {
  invoiceNumber: string;
  responseCode: string;
  responseBody: string;
  saleTime: string;
  syncTime: string;
  status: string;
}

export interface AuditorQueryParams {
  companyId: number;
  branchId?: number;
  includeAllBranches?: boolean;
  from?: string;
  to?: string;
}

export const posAuditorApi = api.injectEndpoints({
  endpoints: (build) => ({
    getAuditorBills: build.query<{ bills: AuditorBill[]; gaps: number[] }, AuditorQueryParams>(
      {
        query: ({ companyId, branchId, includeAllBranches, from, to }) => ({
          url: `/pos/auditor/bills`,
          method: "GET",
          params: { companyId, branchId, includeAllBranches, from, to },
        }),
      },
    ),
    getAuditorVoids: build.query<AuditorVoid[], AuditorQueryParams>(
      {
        query: ({ companyId, branchId, includeAllBranches, from, to }) => ({
          url: `/pos/auditor/voids`,
          method: "GET",
          params: { companyId, branchId, includeAllBranches, from, to },
        }),
      },
    ),
    getAuditorAuditTrail: build.query<AuditorAuditLog[], AuditorQueryParams>(
      {
        query: ({ companyId, branchId, includeAllBranches, from, to }) => ({
          url: `/pos/auditor/audit-trail`,
          method: "GET",
          params: { companyId, branchId, includeAllBranches, from, to },
        }),
      },
    ),
    getAuditorCbmsLogs: build.query<AuditorCbmsLog[], AuditorQueryParams>(
      {
        query: ({ companyId, branchId, includeAllBranches, from, to }) => ({
          url: `/pos/auditor/cbms-logs`,
          method: "GET",
          params: { companyId, branchId, includeAllBranches, from, to },
        }),
      },
    ),
    downloadDossier: build.mutation<Blob, AuditorQueryParams>(
      {
        queryFn: async ({ companyId, branchId, includeAllBranches, from, to }) => {
          try {
            const response = await axiosInstance.get("/api/v1/pos/auditor/dossier", {
              params: { companyId, branchId, includeAllBranches, from, to },
              responseType: "blob",
            });
            return { data: response.data as Blob };
          } catch (error) {
            return { error: { error: String(error) } as ApiError };
          }
        },
      },
    ),
  }),
});

export const {
  useGetAuditorBillsQuery,
  useGetAuditorVoidsQuery,
  useGetAuditorAuditTrailQuery,
  useGetAuditorCbmsLogsQuery,
  useDownloadDossierMutation,
} = posAuditorApi;
