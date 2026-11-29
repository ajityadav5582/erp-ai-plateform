/**
 * Authentication utility functions.
 *
 * Provides helpers for managing authentication state in the browser,
 * including token storage (dual cookie + localStorage persistence),
 * retrieval, and cleanup.
 */

const STORAGE_ACCESS_TOKEN_KEY = "erpai.access_token";
const STORAGE_REFRESH_TOKEN_KEY = "erpai.refresh_token";
const STORAGE_TENANT_ID_KEY = "erpai.tenant_id";

function readStorage(key: string): string | null {
  if (typeof window === "undefined") return null;
  try {
    return window.localStorage.getItem(key);
  } catch {
    return null;
  }
}

function writeStorage(key: string, value: string): void {
  if (typeof window === "undefined") return;
  try {
    window.localStorage.setItem(key, value);
  } catch {
    // Quota exceeded or private browsing mode
  }
}

function removeStorage(key: string): void {
  if (typeof window === "undefined") return;
  try {
    window.localStorage.removeItem(key);
  } catch {
    // Ignore
  }
}

/**
 * Reads a single cookie value by name.
 *
 * Cookie values may legitimately contain `=` (base64 padding, and JWT segments
 * produced by some encoders). Splitting on the first `=` only, and URL-decoding,
 * handles both standard and padded values.
 */
function readCookie(name: string): string | null {
  if (typeof document === "undefined") return null;

  const prefix = `${name}=`;
  for (const part of document.cookie.split(";")) {
    const row = part.trim();
    if (row.startsWith(prefix)) {
      const raw = row.slice(prefix.length);
      if (!raw) return null;
      try {
        return decodeURIComponent(raw);
      } catch {
        // Value was not URI-encoded; return it verbatim.
        return raw;
      }
    }
  }
  return null;
}

/**
 * Retrieves the access token from cookies or localStorage fallback.
 */
export function getAccessToken(): string | null {
  return readCookie("access_token") ?? readStorage(STORAGE_ACCESS_TOKEN_KEY);
}

/**
 * Retrieves the refresh token from cookies or localStorage fallback.
 */
export function getRefreshToken(): string | null {
  return readCookie("refresh_token") ?? readStorage(STORAGE_REFRESH_TOKEN_KEY);
}

/**
 * Retrieves the tenant ID from cookies or localStorage fallback.
 */
export function getTenantId(): string | null {
  return readCookie("tenant_id") ?? readStorage(STORAGE_TENANT_ID_KEY);
}

/**
 * Checks if the user is authenticated (has a valid access token).
 */
export function isAuthenticated(): boolean {
  return !!getAccessToken();
}

/**
 * Clears all authentication cookies and storage keys.
 */
export function clearAuthCookies(): void {
  if (typeof document !== "undefined") {
    const secure =
      process.env.NODE_ENV === "production" ? "; Secure" : "";
    for (const name of ["access_token", "refresh_token", "tenant_id"]) {
      document.cookie = `${name}=; path=/; max-age=0; SameSite=Lax${secure}`;
    }
  }

  removeStorage(STORAGE_ACCESS_TOKEN_KEY);
  removeStorage(STORAGE_REFRESH_TOKEN_KEY);
  removeStorage(STORAGE_TENANT_ID_KEY);
}

/**
 * Options for {@link setAuthCookies}.
 */
export interface SetAuthCookiesOptions {
  /** Access-token lifetime in seconds (default 900 = 15 minutes). */
  accessTokenMaxAge?: number;
  /** Refresh-token lifetime in seconds (default 604800 = 7 days). */
  refreshTokenMaxAge?: number;
}

/**
 * Sets authentication tokens across cookies and localStorage.
 */
export function setAuthCookies(
  accessToken: string,
  refreshToken: string,
  tenantId: string,
  options?: SetAuthCookiesOptions
): void {
  if (typeof document !== "undefined") {
    const isProduction = process.env.NODE_ENV === "production";
    const secure = isProduction ? "; Secure" : "";
    const sameSite = "; SameSite=Lax";

    const accessTokenMaxAge = options?.accessTokenMaxAge ?? 900;
    const refreshTokenMaxAge = options?.refreshTokenMaxAge ?? 604800;

    document.cookie = `access_token=${accessToken}; path=/; max-age=${accessTokenMaxAge}${secure}${sameSite}`;
    document.cookie = `refresh_token=${refreshToken}; path=/; max-age=${refreshTokenMaxAge}${secure}${sameSite}`;
    document.cookie = `tenant_id=${tenantId}; path=/; max-age=${refreshTokenMaxAge}${secure}${sameSite}`;
  }

  writeStorage(STORAGE_ACCESS_TOKEN_KEY, accessToken);
  writeStorage(STORAGE_REFRESH_TOKEN_KEY, refreshToken);
  writeStorage(STORAGE_TENANT_ID_KEY, tenantId);
}
