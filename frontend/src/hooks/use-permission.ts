import { useCallback, useMemo } from "react";
import { useAppSelector } from "@/store/hooks";

export const ADMIN_ROLES = new Set(["SUPER_ADMIN", "TENANT_ADMIN", "OWNER", "ADMIN"]);
const EMPTY_STRINGS: string[] = [];

export function checkPermissionMatch(userPermissions: string[], permission: string): boolean {
  if (!permission) return true;
  if (userPermissions.includes(permission)) return true;

  // Backward compatibility alias pairs
  if (permission === "USER_VIEW" && userPermissions.includes("USER_READ")) return true;
  if (permission === "ROLE_VIEW" && userPermissions.includes("ROLE_READ")) return true;
  if (permission === "BRANCH_VIEW" && userPermissions.includes("BRANCH_READ")) return true;
  if (permission === "DEPARTMENT_VIEW" && userPermissions.includes("DEPARTMENT_READ")) return true;
  if (permission === "PERMISSION_VIEW" && userPermissions.includes("PERMISSION_READ")) return true;
  if (permission === "REPORTING_VIEW" && userPermissions.includes("REPORT_VIEW")) return true;
  if (permission === "REPORT_VIEW" && userPermissions.includes("REPORTING_VIEW")) return true;

  // Granular master data permissions fallback to general inventory permissions
  if (
    (permission === "BRAND_VIEW" ||
      permission === "UNIT_VIEW" ||
      permission === "PRODUCT_CATEGORY_VIEW" ||
      permission === "PRODUCT_VIEW" ||
      permission === "WAREHOUSE_VIEW") &&
    userPermissions.includes("INVENTORY_VIEW")
  ) {
    return true;
  }
  if (
    (permission === "BRAND_CREATE" ||
      permission === "UNIT_CREATE" ||
      permission === "PRODUCT_CATEGORY_CREATE" ||
      permission === "PRODUCT_CREATE" ||
      permission === "WAREHOUSE_CREATE") &&
    userPermissions.includes("INVENTORY_CREATE")
  ) {
    return true;
  }
  if (
    (permission === "BRAND_UPDATE" ||
      permission === "UNIT_UPDATE" ||
      permission === "PRODUCT_CATEGORY_UPDATE" ||
      permission === "PRODUCT_UPDATE" ||
      permission === "WAREHOUSE_UPDATE") &&
    userPermissions.includes("INVENTORY_UPDATE")
  ) {
    return true;
  }
  if (
    (permission === "BRAND_DELETE" ||
      permission === "UNIT_DELETE" ||
      permission === "PRODUCT_CATEGORY_DELETE" ||
      permission === "PRODUCT_DELETE" ||
      permission === "WAREHOUSE_DELETE") &&
    userPermissions.includes("INVENTORY_DELETE")
  ) {
    return true;
  }

  return false;
}

/**
 * Checks if the current authenticated user has a specific permission.
 *
 * @param permission - The permission code to check (e.g. "PR_VIEW", "PURCHASE_ORDER_CREATE")
 * @returns true if the user has the permission, false otherwise
 */
export function useHasPermission(permission: string): boolean {
  const permissions = useAppSelector((state) => state.auth.user?.permissions ?? []);
  const roles = useAppSelector((state) => state.auth.user?.roles ?? []);
  return useMemo(
    () => {
      if (roles.some((role) => ADMIN_ROLES.has(role))) return true;
      return checkPermissionMatch(permissions, permission);
    },
    [permissions, roles, permission]
  );
}

/**
 * Checks if the current authenticated user has any of the specified permissions.
 *
 * @param permissions - Array of permission codes to check
 * @returns true if the user has at least one of the permissions
 */
export function useHasAnyPermission(permissions: string[]): boolean {
  const userPermissions = useAppSelector((state) => state.auth.user?.permissions ?? []);
  const roles = useAppSelector((state) => state.auth.user?.roles ?? []);
  return useMemo(() => {
    if (roles.some((role) => ADMIN_ROLES.has(role))) return true;
    if (permissions.length === 0) return true;
    return permissions.some((p) => checkPermissionMatch(userPermissions, p));
  }, [userPermissions, roles, permissions]);
}

/**
 * Checks if the current authenticated user has all of the specified permissions.
 *
 * @param permissions - Array of permission codes to check
 * @returns true if the user has all of the permissions
 */
export function useHasAllPermissions(permissions: string[]): boolean {
  const userPermissions = useAppSelector((state) => state.auth.user?.permissions ?? []);
  const roles = useAppSelector((state) => state.auth.user?.roles ?? []);
  return useMemo(() => {
    if (roles.some((role) => ADMIN_ROLES.has(role))) return true;
    if (permissions.length === 0) return true;
    return permissions.every((p) => checkPermissionMatch(userPermissions, p));
  }, [userPermissions, roles, permissions]);
}

/**
 * Returns whether the current authenticated user holds a tenant/system admin role.
 */
export function useIsAdmin(): boolean {
  const roles = useAppSelector((state) => state.auth.user?.roles ?? EMPTY_STRINGS);
  return useMemo(() => roles.some((role) => ADMIN_ROLES.has(role)), [roles]);
}

/**
 * Returns a memoized permission predicate shared by navigation and route guards.
 */
export function usePermissionChecker(): {
  isAdmin: boolean;
  hasPermission: (permission?: string) => boolean;
} {
  const userPermissions = useAppSelector(
    (state) => state.auth.user?.permissions ?? EMPTY_STRINGS
  );
  const isAdmin = useIsAdmin();

  const hasPermission = useCallback(
    (permission?: string) => {
      if (isAdmin) return true;
      if (!permission) return true;
      return checkPermissionMatch(userPermissions, permission);
    },
    [isAdmin, userPermissions]
  );

  return { isAdmin, hasPermission };
}
