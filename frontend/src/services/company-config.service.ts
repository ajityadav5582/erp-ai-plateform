import { api } from "./api";

export interface IrdCompanyConfig {
  id: number;
  tenantId: number;
  companyId: number;
  sellerPan: string;
  apiUsername: string;
  environment: "SANDBOX" | "PRODUCTION";
  cbmsActive: boolean;
  verificationStatus: "NOT_CONFIGURED" | "PENDING_VERIFICATION" | "VERIFIED" | "FAILED";
  lastVerifiedAt?: string | null;
  lastErrorMessage?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PosCompanyConfig {
  id: number;
  tenantId: number;
  companyId: number;
  enabledPaymentMethods: string | null;
  cashRounding: boolean;
  serviceChargePercent: number;
  tipHandling: string;
  defaultRegisterId: number | null;
  defaultWarehouseId: number | null;
  priceListId: number | null;
  restaurantSettings: string | null;
}

export interface CompanyConfigScope {
  tenantId: string | number;
  companyId: number;
}

export interface SaveIrdCompanyConfigPayload {
  sellerPan: string;
  apiUsername: string;
  apiPassword?: string;
  environment: "SANDBOX" | "PRODUCTION";
}

export interface SaveIrdCompanyConfigRequest extends CompanyConfigScope {
  method?: "PUT" | "POST";
  payload: SaveIrdCompanyConfigPayload;
}

export interface ToggleIrdCbmsRequest extends CompanyConfigScope {
  active: boolean;
}

export interface SavePosCompanyConfigPayload {
  enabledPaymentMethods: string | null;
  cashRounding: boolean;
  serviceChargePercent: number;
  tipHandling: "NONE" | "ADD_TO_BILL" | "SEPARATE";
  defaultRegisterId: number | null;
  defaultWarehouseId: number | null;
  priceListId: number | null;
  restaurantSettings: string;
}

export interface SavePosCompanyConfigRequest extends CompanyConfigScope {
  payload: SavePosCompanyConfigPayload;
}

export const companyConfigApi = api.injectEndpoints({
  endpoints: (build) => ({
    getIrdCompanyConfig: build.query<IrdCompanyConfig | null, CompanyConfigScope>({
      async queryFn({ tenantId, companyId }, _api, _extraOptions, baseQuery) {
        const result = await baseQuery({
          url: "/ird/company-config",
          method: "GET",
          params: { tenantId, companyId },
        });
        if (result.error) {
          if (result.error.status === 404) {
            return { data: null };
          }
          return { error: result.error };
        }
        return { data: result.data as IrdCompanyConfig };
      },
      providesTags: (_res, _err, arg) => [
        { type: "IrdConfig", id: `${arg.tenantId}:${arg.companyId}` },
        "IrdConfig",
      ],
    }),

    verifyIrdCompanyConfig: build.mutation<IrdCompanyConfig, CompanyConfigScope>({
      query: ({ tenantId, companyId }) => ({
        url: "/ird/company-config/verify",
        method: "POST",
        params: { tenantId, companyId },
      }),
      invalidatesTags: ["IrdConfig"],
    }),

    saveIrdCompanyConfig: build.mutation<IrdCompanyConfig, SaveIrdCompanyConfigRequest>({
      query: ({ tenantId, companyId, method = "PUT", payload }) => ({
        url: "/ird/company-config",
        method,
        params: { tenantId, companyId },
        data: payload,
      }),
      invalidatesTags: ["IrdConfig"],
    }),

    toggleIrdCbmsActivation: build.mutation<IrdCompanyConfig, ToggleIrdCbmsRequest>({
      query: ({ tenantId, companyId, active }) => ({
        url: `/ird/company-config/${active ? "activate-cbms" : "deactivate-cbms"}`,
        method: "POST",
        params: { tenantId, companyId },
      }),
      invalidatesTags: ["IrdConfig"],
    }),

    getPosCompanyConfig: build.query<PosCompanyConfig | null, CompanyConfigScope>({
      async queryFn({ tenantId, companyId }, _api, _extraOptions, baseQuery) {
        const result = await baseQuery({
          url: "/pos/company-config",
          method: "GET",
          params: { tenantId, companyId },
        });
        if (result.error) {
          if (result.error.status === 404) {
            return { data: null };
          }
          return { error: result.error };
        }
        return { data: result.data as PosCompanyConfig };
      },
      providesTags: (_res, _err, arg) => [
        { type: "PosCompanyConfig", id: `${arg.tenantId}:${arg.companyId}` },
        "PosCompanyConfig",
      ],
    }),

    savePosCompanyConfig: build.mutation<PosCompanyConfig, SavePosCompanyConfigRequest>({
      query: ({ tenantId, companyId, payload }) => ({
        url: "/pos/company-config",
        method: "PUT",
        params: { tenantId, companyId },
        data: payload,
      }),
      invalidatesTags: ["PosCompanyConfig"],
    }),
  }),
});

export const {
  useGetIrdCompanyConfigQuery,
  useVerifyIrdCompanyConfigMutation,
  useSaveIrdCompanyConfigMutation,
  useToggleIrdCbmsActivationMutation,
  useGetPosCompanyConfigQuery,
  useSavePosCompanyConfigMutation,
} = companyConfigApi;
