import { api } from "./api";

export type PaymentProviderType = "ESEWA" | "KHALTI" | "FONEPAY" | "BANK_TRANSFER";
export type PaymentMode = "SANDBOX" | "LIVE";
export type PaymentQrMode = "DYNAMIC_API" | "STATIC_QR" | "NOT_APPLICABLE";
export type PaymentSourceType =
  | "POS_ORDER"
  | "RESTAURANT_TABLE"
  | "SALES_INVOICE"
  | "CUSTOMER_RECEIPT"
  | "ADMIN_SMOKE_TEST";
export type PaymentStatus =
  | "INITIATED"
  | "PENDING"
  | "CONFIRMED"
  | "FAILED"
  | "EXPIRED"
  | "CANCELLED"
  | "REFUNDED";

export interface PaymentConfigResponse {
  id: number;
  tenantId: number;
  companyId: number;
  branchId: number | null;
  provider: PaymentProviderType;
  mode: PaymentMode;
  qrMode: PaymentQrMode;
  merchantCode: string | null;
  terminalId: string | null;
  apiUsername: string | null;
  hasSecretKey: boolean;
  secretKeyMasked: string | null;
  staticQrPayload: string | null;
  bankAccountName: string | null;
  bankAccountNumber: string | null;
  bankName: string | null;
  clearingAccountId: number | null;
  enabled: boolean;
  lastVerifiedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface UpsertPaymentConfigPayload {
  branchId?: number | null;
  provider: PaymentProviderType;
  mode?: PaymentMode;
  qrMode?: PaymentQrMode;
  merchantCode?: string | null;
  terminalId?: string | null;
  apiUsername?: string | null;
  secretKey?: string | null;
  staticQrPayload?: string | null;
  bankAccountName?: string | null;
  bankAccountNumber?: string | null;
  bankName?: string | null;
  clearingAccountId?: number | null;
  enabled?: boolean;
}

export interface PaymentIntentResponse {
  transactionId: number;
  internalRef: string;
  providerRef: string | null;
  provider: PaymentProviderType;
  mode: PaymentMode;
  qrMode: PaymentQrMode;
  status: PaymentStatus;
  amount: number;
  currency: string;
  qrPayload: string | null;
  redirectUrl: string | null;
  bankAccountName: string | null;
  bankAccountNumber: string | null;
  bankName: string | null;
  clearingAccountId: number | null;
  expiresAt: string | null;
  formFields?: Record<string, string> | null;
}

export interface EnabledPaymentProviderSummary {
  provider: PaymentProviderType;
  mode: PaymentMode;
  qrMode: PaymentQrMode;
  bankAccountName: string | null;
  bankAccountNumber: string | null;
  bankName: string | null;
  staticQrPayload: string | null;
  clearingAccountId: number | null;
}

export interface PaymentStatusResponse {
  transactionId: number;
  internalRef: string;
  providerRef: string | null;
  provider: PaymentProviderType;
  sourceType: PaymentSourceType;
  sourceId: number | null;
  status: PaymentStatus;
  amount: number;
  currency: string;
  clearingAccountId: number | null;
  verifiedAt: string | null;
  expiresAt: string | null;
}

export interface InitiatePaymentPayload {
  branchId?: number | null;
  provider: PaymentProviderType;
  sourceType: PaymentSourceType;
  sourceId?: number | null;
  amount: number;
  currency?: string;
  idempotencyKey: string;
  description?: string;
  returnUrl?: string;
  failureUrl?: string;
  customerName?: string;
  customerPhone?: string;
}

export interface InitiatePaymentParams {
  tenantId?: string | number;
  companyId?: number;
  payload: InitiatePaymentPayload;
}

export interface GetPaymentStatusParams {
  internalRef: string;
  tenantId?: string | number;
  companyId?: number;
}

export interface ConfirmManualPaymentParams {
  internalRef: string;
  reference: string;
  amount?: string;
  tenantId?: string | number;
  companyId?: number;
}

export interface GetPaymentConfigsParams {
  tenantId?: string | number;
  companyId: number;
  branchId?: number | null;
}

export interface SavePaymentConfigParams {
  tenantId?: string | number;
  companyId: number;
  payload: UpsertPaymentConfigPayload;
}

export interface PaymentConfigActionParams {
  id: number;
  tenantId?: string | number;
  companyId: number;
}

export const paymentConfigApi = api.injectEndpoints({
  endpoints: (build) => ({
    getPaymentConfigs: build.query<PaymentConfigResponse[], GetPaymentConfigsParams>({
      query: ({ tenantId, companyId, branchId }) => ({
        url: "/integration/payments/config",
        method: "GET",
        params: {
          ...(tenantId !== undefined ? { tenantId } : {}),
          companyId,
          ...(branchId !== undefined && branchId !== null ? { branchId } : {}),
        },
      }),
      providesTags: ["PaymentConfig"],
    }),

    savePaymentConfig: build.mutation<PaymentConfigResponse, SavePaymentConfigParams>({
      query: ({ tenantId, companyId, payload }) => ({
        url: "/integration/payments/config",
        method: "PUT",
        params: {
          ...(tenantId !== undefined ? { tenantId } : {}),
          companyId,
        },
        data: payload,
      }),
      invalidatesTags: ["PaymentConfig"],
    }),

    testPaymentConfig: build.mutation<PaymentConfigResponse, PaymentConfigActionParams>({
      query: ({ id, tenantId, companyId }) => ({
        url: `/integration/payments/config/${id}/test`,
        method: "POST",
        params: {
          ...(tenantId !== undefined ? { tenantId } : {}),
          companyId,
        },
      }),
      invalidatesTags: ["PaymentConfig"],
    }),

    runSmokeTest: build.mutation<PaymentIntentResponse, PaymentConfigActionParams>({
      query: ({ id, tenantId, companyId }) => ({
        url: `/integration/payments/config/${id}/smoke-test`,
        method: "POST",
        params: {
          ...(tenantId !== undefined ? { tenantId } : {}),
          companyId,
        },
      }),
      invalidatesTags: ["PaymentConfig"],
    }),

    getEnabledProvidersForBranch: build.query<
      EnabledPaymentProviderSummary[],
      GetPaymentConfigsParams
    >({
      query: ({ tenantId, companyId, branchId }) => ({
        url: "/integration/payments/enabled",
        method: "GET",
        params: {
          ...(tenantId !== undefined ? { tenantId } : {}),
          companyId,
          ...(branchId !== undefined && branchId !== null ? { branchId } : {}),
        },
      }),
      providesTags: ["PaymentConfig"],
    }),

    initiatePayment: build.mutation<PaymentIntentResponse, InitiatePaymentParams>({
      query: ({ tenantId, companyId, payload }) => ({
        url: "/integration/payments/initiate",
        method: "POST",
        params: {
          ...(tenantId !== undefined ? { tenantId } : {}),
          ...(companyId !== undefined ? { companyId } : {}),
        },
        data: payload,
      }),
    }),

    getPaymentStatus: build.query<PaymentStatusResponse, GetPaymentStatusParams>({
      query: ({ internalRef, tenantId, companyId }) => ({
        url: `/integration/payments/${encodeURIComponent(internalRef)}/status`,
        method: "GET",
        params: {
          ...(tenantId !== undefined ? { tenantId } : {}),
          ...(companyId !== undefined ? { companyId } : {}),
        },
      }),
    }),

    confirmManualPayment: build.mutation<PaymentStatusResponse, ConfirmManualPaymentParams>({
      query: ({ internalRef, reference, amount, tenantId, companyId }) => ({
        url: `/integration/payments/${encodeURIComponent(internalRef)}/confirm-manual`,
        method: "POST",
        params: {
          ...(tenantId !== undefined ? { tenantId } : {}),
          ...(companyId !== undefined ? { companyId } : {}),
        },
        data: {
          reference,
          ...(amount !== undefined ? { amount } : {}),
        },
      }),
    }),

    recheckPayment: build.mutation<PaymentStatusResponse, GetPaymentStatusParams>({
      query: ({ internalRef, tenantId, companyId }) => ({
        url: `/integration/payments/${encodeURIComponent(internalRef)}/recheck`,
        method: "POST",
        params: {
          ...(tenantId !== undefined ? { tenantId } : {}),
          ...(companyId !== undefined ? { companyId } : {}),
        },
      }),
    }),
  }),
});

export const {
  useGetPaymentConfigsQuery,
  useSavePaymentConfigMutation,
  useTestPaymentConfigMutation,
  useRunSmokeTestMutation,
  useGetEnabledProvidersForBranchQuery,
  useInitiatePaymentMutation,
  useLazyGetPaymentStatusQuery,
  useConfirmManualPaymentMutation,
  useRecheckPaymentMutation,
} = paymentConfigApi;
