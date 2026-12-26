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
 * Public authentication endpoints that must never carry a stale
 * `Authorization` header or organization-scoping headers, so a previous
 * user's session cannot poison another user's login / refresh request.
 *
 * The gateway base URL is already prefixed, so match both the relative path
 * (`/identity/auth/login`) and any absolute URL ending in that path.
 */
const PUBLIC_AUTH_PATHS = [
  "/identity/auth/login",
  "/identity/auth/refresh",
  "/identity/auth/logout",
  "/identity/auth/register",
  "/identity/auth/forgot-password",
  "/identity/auth/reset-password",
  "/auth/login",
  "/auth/refresh",
  "/auth/logout",
  "/auth/register",
  "/auth/forgot-password",
  "/auth/reset-password",
];

function isPublicAuthPath(url: string): boolean {
  if (!url) return false;
  const path = url.split("?")[0]!.split("#")[0]!;
  return PUBLIC_AUTH_PATHS.some((p) => path === p || path.endsWith(p));
}

/**
 * Attaches the JWT request/response interceptors to the shared Axios instance.
 *
 * - Request: injects the current access token (Bearer) plus the active
 *   company / fiscal-year selection headers. Tenant information is carried
 *   inside the JWT claims, so no separate X-Tenant-ID header is sent.
 *   Public auth endpoints (`/auth/login`, `/auth/refresh`, ...) are
 *   explicitly excluded so a stale token / tenant / company / branch /
 *   fiscal-year selection from a previous user is never attached to them.
 * - Response: on a 401, transparently refreshes the access token once and
 *   replays the original request. If refresh fails, the app is notified so it
 *   can clear the session and redirect to login.
 *
 * This must be called once at application startup (wired from `services/api.ts`).
 */
export function setupInterceptors(): void {
  axiosInstance.interceptors.request.use(
    async (config: InternalAxiosRequestConfig) => {
      const isAuthEndpoint = isPublicAuthPath(config.url ?? "");

      const token = getAccessToken();
      if (token && !isAuthEndpoint && config.headers) {
        config.headers.Authorization = `Bearer ${token}`;
      }

      // Business scope: business services (inventory, ...) read the selected
      // company and fiscal year from these headers instead of query params.
      // Never attach these to public auth endpoints.
      const selection = readActiveFiscalSelection();
      if (selection && !isAuthEndpoint && config.headers) {
        if (typeof selection.companyId === "number" && Number.isInteger(selection.companyId) && selection.companyId > 0) {
          config.headers["X-Company-Id"] = String(selection.companyId);
        }
        if (typeof selection.fiscalYearId === "number" && Number.isInteger(selection.fiscalYearId) && selection.fiscalYearId > 0) {
          config.headers["X-Fiscal-Year-Id"] = String(selection.fiscalYearId);
        }
      }

      // Branch scope: use the Redux branch slice as the single source of truth.
      // Only attach X-Branch-Id once branches are loaded for the currently
      // selected company, preventing stale cross-company branch IDs from being
      // sent during a company switch (which caused 403s on active/menu).
      // Never attach to public auth endpoints.
      try {
        if (isAuthEndpoint) {
          return config;
        }
        const { store } = await import("@/store");
        const branchState = (store.getState() as { branch?: {
          activeCompanyId: number | null;
          activeBranchId: number | null;
          availableBranches: { id: number }[];
          loaded: boolean;
        } }).branch;
        const fiscalSelection = readActiveFiscalSelection();
        const activeCompanyId = fiscalSelection?.companyId ?? null;
        const branchId = branchState?.activeBranchId ?? null;
        const branchCompanyId = branchState?.activeCompanyId ?? null;
        const branchLoaded = branchState?.loaded === true;
        if (
          branchLoaded &&
          typeof branchId === "number" &&
          Number.isInteger(branchId) &&
          branchId > 0 &&
          branchCompanyId != null &&
          activeCompanyId != null &&
          String(branchCompanyId) === String(activeCompanyId) &&
          config.headers
        ) {
          config.headers["X-Branch-Id"] = String(branchId);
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

      const isAuthEndpoint = isPublicAuthPath(originalRequest?.url ?? "");
      const isUnauthorized = error.response?.status === 401;
      const canRetry =
        !!originalRequest &&
        !isAuthEndpoint &&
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
