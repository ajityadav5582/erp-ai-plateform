import { api } from "./api";
import type { PageResponse } from "@/types/api";

export interface Brand {
  id: number;
  tenantId: number;
  companyId: number;
  name: string;
  code: string | null;
  description: string | null;
  isActive: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateBrandRequest {
  name: string;
  code?: string;
  description?: string;
}

export interface UpdateBrandRequest {
  name?: string;
  code?: string;
  description?: string;
  isActive?: boolean;
}

export const brandApi = api.injectEndpoints({
  endpoints: (build) => ({
    getBrands: build.query<PageResponse<Brand>, { page?: number; size?: number } | void>({
      query: (params) => ({
        url: "/inventory/brands",
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["Brand"],
    }),

    getActiveBrands: build.query<Brand[], void>({
      query: () => ({
        url: "/inventory/brands/active",
        method: "GET",
      }),
      providesTags: ["Brand"],
    }),

    getBrand: build.query<Brand, number>({
      query: (id) => ({
        url: `/inventory/brands/${id}`,
        method: "GET",
      }),
      providesTags: (_res, _err, id) => [{ type: "Brand", id }],
    }),

    createBrand: build.mutation<Brand, CreateBrandRequest>({
      query: (data) => ({
        url: "/inventory/brands",
        method: "POST",
        data,
      }),
      invalidatesTags: ["Brand"],
    }),

    updateBrand: build.mutation<Brand, { id: number; data: UpdateBrandRequest }>({
      query: ({ id, data }) => ({
        url: `/inventory/brands/${id}`,
        method: "PUT",
        data,
      }),
      invalidatesTags: ["Brand"],
    }),

    deleteBrand: build.mutation<void, number>({
      query: (id) => ({
        url: `/inventory/brands/${id}`,
        method: "DELETE",
      }),
      invalidatesTags: ["Brand"],
    }),
  }),
});

export const {
  useGetBrandsQuery,
  useGetActiveBrandsQuery,
  useGetBrandQuery,
  useCreateBrandMutation,
  useUpdateBrandMutation,
  useDeleteBrandMutation,
} = brandApi;

