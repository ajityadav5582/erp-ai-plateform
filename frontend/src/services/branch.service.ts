import { api } from "./api";
import type { PageResponse } from "@/types/api";

export type BranchStatus = "ACTIVE" | "INACTIVE";

export interface BranchListResponse {
  id: number;
  companyId: number;
  branchCode: string;
  branchName: string;
  isHeadOffice?: boolean;
  address?: string | null;
  wardNo?: string | null;
  status: BranchStatus;
  createdAt: string;
}

export interface MyBranch {
  id: number;
  companyId: number;
  branchCode: string;
  branchName: string;
  status: BranchStatus;
  isHeadOffice: boolean;
  isPrimary: boolean;
}

export interface Branch {
  id: number;
  tenantId: number;
  companyId: number;
  branchCode: string;
  branchName: string;
  address?: string | null;
  wardNo?: string | null;
  isHeadOffice?: boolean;
  provinceId?: number | null;
  districtId?: number | null;
  localLevelId?: number | null;
  defaultWarehouseId?: number | null;
  status: BranchStatus;
  createdAt: string;
  updatedAt: string;
  createdBy: string;
  updatedBy: string;
  version: number;
}

export interface CreateBranchRequest {
  branchCode: string;
  branchName: string;
  address?: string;
  wardNo?: string;
  provinceId?: number | null;
  districtId?: number | null;
  localLevelId?: number | null;
  autoProvisionWarehouse?: boolean;
}

export interface UpdateBranchRequest {
  branchCode?: string;
  branchName?: string;
  address?: string;
  wardNo?: string;
  provinceId?: number | null;
  districtId?: number | null;
  localLevelId?: number | null;
}

export interface GetBranchesParams {
  page?: number;
  size?: number;
  sort?: string;
  search?: string;
  status?: BranchStatus;
}

/**
 * Branch API endpoints with RTK Query caching and invalidation.
 */
export const branchApi = api.injectEndpoints({
  endpoints: (build) => ({
    getBranches: build.query<PageResponse<BranchListResponse>, GetBranchesParams | void>({
      query: (params) => ({
        url: "/identity/branches",
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["Branch"],
    }),

    getBranch: build.query<Branch, number>({
      query: (branchId) => ({
        url: `/identity/branches/${branchId}`,
        method: "GET",
      }),
      providesTags: (_result, _error, branchId) => [{ type: "Branch", id: branchId }],
    }),

    createBranch: build.mutation<Branch, CreateBranchRequest>({
      query: (body) => ({
        url: "/identity/branches",
        method: "POST",
        data: body,
      }),
      invalidatesTags: ["Branch", "Warehouse"],
    }),

    updateBranch: build.mutation<Branch, { branchId: number; data: UpdateBranchRequest }>({
      query: ({ branchId, data }) => ({
        url: `/identity/branches/${branchId}`,
        method: "PUT",
        data,
      }),
      invalidatesTags: (_result, _error, { branchId }) => [
        { type: "Branch", id: branchId },
        "Branch",
      ],
    }),

    activateBranch: build.mutation<Branch, number>({
      query: (branchId) => ({
        url: `/identity/branches/${branchId}/activate`,
        method: "POST",
      }),
      invalidatesTags: (_result, _error, branchId) => [
        { type: "Branch", id: branchId },
        "Branch",
      ],
    }),

    deactivateBranch: build.mutation<Branch, number>({
      query: (branchId) => ({
        url: `/identity/branches/${branchId}/deactivate`,
        method: "POST",
      }),
      invalidatesTags: (_result, _error, branchId) => [
        { type: "Branch", id: branchId },
        "Branch",
      ],
    }),

    deleteBranch: build.mutation<void, number>({
      query: (branchId) => ({
        url: `/identity/branches/${branchId}`,
        method: "DELETE",
      }),
      invalidatesTags: ["Branch"],
    }),
  }),
});

export const {
  useGetBranchesQuery,
  useGetBranchQuery,
  useCreateBranchMutation,
  useUpdateBranchMutation,
  useActivateBranchMutation,
  useDeactivateBranchMutation,
  useDeleteBranchMutation,
} = branchApi;
