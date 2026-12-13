import type {
  AxiosError,
  AxiosResponse,
  InternalAxiosRequestConfig,
} from "axios";
import { axiosInstance } from "./http-client";
import { readActiveFiscalSelection } from "./business-context";
import {
  getAccessToken,
  executeTokenRefresh,
  notifyUnauthenticated,
} from "./token-store";

/**
 * Internal request config extension used by the auth-refresh flow.
 */
interface AuthRequestConfig extends InternalAxiosRequestConfig {
  /** Marks a request that has already been retried after a 401. */
  _retry?: boolean;
  /** Opt-out flag so refresh/me calls don't trigger the refresh loop. */
  _skipAuthRefresh?: boolean;
}

/**
 * Attaches the JWT request/response interceptors to the shared Axios instance.
 *
 * - Request: injects the current access token (Bearer) plus the active
 *   company / fiscal-year selection headers. Tenant information is carried
 *   inside the JWT claims, so no separate X-Tenant-ID header is sent.
 * - Response: on a 401, transparently refreshes the access token once and
 *   replays the original request. If refresh fails, the app is notified so it
 *   can clear the session and redirect to login.
 *
 * This must be called once at application startup (wired from `services/api.ts`).
 */
export function setupInterceptors(): void {
  axiosInstance.interceptors.request.use(
    async (config: InternalAxiosRequestConfig) => {
      const token = getAccessToken();
      if (token && config.headers) {
        config.headers.Authorization = `Bearer ${token}`;
      }

      // Business scope: business services (inventory, ...) read the selected
      // company and fiscal year from these headers instead of query params.
      const selection = readActiveFiscalSelection();
      if (selection && config.headers) {
        if (typeof selection.companyId === "number" && Number.isInteger(selection.companyId) && selection.companyId > 0) {
          config.headers["X-Company-Id"] = String(selection.companyId);
        }
        if (typeof selection.fiscalYearId === "number" && Number.isInteger(selection.fiscalYearId) && selection.fiscalYearId > 0) {
          config.headers["X-Fiscal-Year-Id"] = String(selection.fiscalYearId);
        }
      }

      // Branch scope: use the Redux branch slice as the single source of truth.
      // The slice persists its selection to localStorage, so reading it through
      // the store keeps the interceptor consistent with the app shell.
      try {
        const { store } = await import("@/store");
        const { clearBranchSelection } = await import("@/store/slices/branch.slice");
        const branchState = (store.getState() as { branch?: {
          activeBranchId: number | null;
          availableBranches: { id: number }[];
          loaded: boolean;
        } }).branch;
        const branchId = branchState?.activeBranchId ?? null;
        if (
          typeof branchId === "number" &&
          Number.isInteger(branchId) &&
          branchId > 0 &&
          config.headers
        ) {
          const available = branchState?.availableBranches ?? [];
          const isStale =
            branchState?.loaded === true &&
            available.length > 0 &&
            !available.some((branch) => branch.id === branchId);
          if (isStale) {
            store.dispatch(clearBranchSelection());
          } else {
            config.headers["X-Branch-Id"] = String(branchId);
          }
        }
      } catch {
        // Never block a request because branch state could not be read.
      }

      return config;
    },
    (error: AxiosError) => Promise.reject(error)
  );

  axiosInstance.interceptors.response.use(
    (response: AxiosResponse) => response,
    async (error: AxiosError) => {
      const originalRequest = error.config as AuthRequestConfig | undefined;

      const isUnauthorized = error.response?.status === 401;
      const canRetry =
        !!originalRequest &&
        !originalRequest._retry &&
        !originalRequest._skipAuthRefresh;

      if (isUnauthorized && canRetry) {
        originalRequest._retry = true;

        const newAccessToken = await executeTokenRefresh();
        if (newAccessToken && originalRequest.headers) {
          originalRequest.headers.Authorization = `Bearer ${newAccessToken}`;
          return axiosInstance(originalRequest);
        }

        // Refresh failed (or no handler) — session is unrecoverable.
        notifyUnauthenticated();
      }

      return Promise.reject(error);
    }
  );
}
