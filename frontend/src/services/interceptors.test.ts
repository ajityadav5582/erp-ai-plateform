import assert from "node:assert/strict";
import { AxiosError, AxiosHeaders, type AxiosResponse, type InternalAxiosRequestConfig } from "axios";

function installFakeBrowserStorage(): Map<string, string> {
  const storage = new Map<string, string>();
  const fakeLocalStorage = {
    getItem: (key: string) => storage.get(key) ?? null,
    setItem: (key: string, value: string) => {
      storage.set(key, String(value));
    },
    removeItem: (key: string) => {
      storage.delete(key);
    },
    clear: () => {
      storage.clear();
    },
    key: (index: number) => Array.from(storage.keys())[index] ?? null,
    get length() {
      return storage.size;
    },
  };

  Object.defineProperty(globalThis, "window", {
    value: { localStorage: fakeLocalStorage },
    configurable: true,
    writable: true,
  });

  return storage;
}

export async function runInterceptorTests(): Promise<void> {
  const storage = installFakeBrowserStorage();
  storage.set(
    "erpai.activeFiscalSelection",
    JSON.stringify({
      companyId: 10,
      fiscalYearId: 3,
      companyName: "Test Co",
      fiscalYearName: "2082/83",
    })
  );

  // Importing `@/services/api` wires setupInterceptors() onto axiosInstance once.
  await import("@/services/api");
  const { axiosInstance } = await import("./http-client");
  const { ACTIVE_BRANCH_SELECTION_STORAGE_KEY } = await import("@/store/slices/branch.slice");
  const { store } = await import("@/store");
  const { clearBranchSelection, setBranchSelection } = await import("@/store/slices/branch.slice");
  const {
    clearTokenSnapshot,
    registerRefreshHandler,
    registerUnauthenticatedHandler,
    setTokenSnapshot,
  } = await import("./token-store");

  const originalAdapter = axiosInstance.defaults.adapter;

  try {
    // 1. Request interceptor injects Bearer token, company, fiscal year, and branch headers.
    setTokenSnapshot({ accessToken: "access-token-1" });
    store.dispatch(setBranchSelection({ branchId: 7, branchName: "Branch 7", companyId: 10 }));

    let capturedHeaders: Record<string, unknown> = {};
    axiosInstance.defaults.adapter = async (config: InternalAxiosRequestConfig): Promise<AxiosResponse> => {
      capturedHeaders = AxiosHeaders.from(config.headers).toJSON();
      return {
        data: { ok: true },
        status: 200,
        statusText: "OK",
        headers: {},
        config,
      };
    };

    await axiosInstance.get("/pos/analytics/summary");
    assert.equal(capturedHeaders["Authorization"], "Bearer access-token-1");
    assert.equal(capturedHeaders["X-Company-Id"], "10");
    assert.equal(capturedHeaders["X-Fiscal-Year-Id"], "3");
    assert.equal(capturedHeaders["X-Branch-Id"], "7");

    // Clearing branch selection removes X-Branch-Id on subsequent requests.
    store.dispatch(clearBranchSelection());
    storage.delete(`${ACTIVE_BRANCH_SELECTION_STORAGE_KEY}.10`);
    await axiosInstance.get("/pos/analytics/summary");
    assert.equal(capturedHeaders["X-Branch-Id"], undefined);

    // 2. Response 401 triggers single token refresh and replays once with new Bearer token.
    let attempts = 0;
    let refreshCalls = 0;
    registerRefreshHandler(async () => {
      refreshCalls++;
      setTokenSnapshot({ accessToken: "refreshed-token-2" });
      return "refreshed-token-2";
    });

    axiosInstance.defaults.adapter = async (config: InternalAxiosRequestConfig): Promise<AxiosResponse> => {
      attempts++;
      const auth = AxiosHeaders.from(config.headers).get("Authorization");
      if (attempts === 1) {
        throw new AxiosError("Unauthorized", "ERR_BAD_REQUEST", config, null, {
          data: { code: "UNAUTHORIZED" },
          status: 401,
          statusText: "Unauthorized",
          headers: {},
          config,
        });
      }
      return {
        data: { replayedWith: auth },
        status: 200,
        statusText: "OK",
        headers: {},
        config,
      };
    };

    const replayResponse = await axiosInstance.get("/procurement/overview");
    assert.equal(attempts, 2);
    assert.equal(refreshCalls, 1);
    assert.deepEqual(replayResponse.data, { replayedWith: "Bearer refreshed-token-2" });

    // Wait for single-flight refresh lock to release (setTimeout(..., 0) in token-store).
    await new Promise((resolve) => setTimeout(resolve, 10));

    // 3. Failed refresh notifies unauthenticated handler and rejects.
    let unauthenticatedCount = 0;
    registerRefreshHandler(async () => null);
    registerUnauthenticatedHandler(() => {
      unauthenticatedCount++;
    });

    axiosInstance.defaults.adapter = async (config: InternalAxiosRequestConfig): Promise<AxiosResponse> => {
      throw new AxiosError("Unauthorized", "ERR_BAD_REQUEST", config, null, {
        data: { code: "UNAUTHORIZED" },
        status: 401,
        statusText: "Unauthorized",
        headers: {},
        config,
      });
    };

    await assert.rejects(() => axiosInstance.get("/finance/ledger"));
    assert.equal(unauthenticatedCount, 1);
  } finally {
    axiosInstance.defaults.adapter = originalAdapter;
    clearTokenSnapshot();
    store.dispatch(clearBranchSelection());
    registerRefreshHandler(async () => null);
    registerUnauthenticatedHandler(() => {});
  }
}
