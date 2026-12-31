import { useMemo } from "react";
import { useAppSelector } from "@/store/hooks";
import { ADMIN_ROLES, checkPermissionMatch } from "@/hooks/use-permission";

export function useHrAccess() {
  const permissions = useAppSelector((state) => state.auth.user?.permissions ?? []);
  const roles = useAppSelector((state) => state.auth.user?.roles ?? []);

  return useMemo(() => {
    const normalizedRoles = roles.map((role) =>
      role.replace(/^ROLE_/, "").toUpperCase()
    );
    const isAdmin = normalizedRoles.some((role) => ADMIN_ROLES.has(role));
    const isHrManager = normalizedRoles.includes("HR_MANAGER");
    const isHrOfficer = normalizedRoles.includes("HR_OFFICER");

    const canViewHr =
      isAdmin ||
      isHrManager ||
      isHrOfficer ||
      checkPermissionMatch(permissions, "HR_VIEW");

    const canManageHr =
      isAdmin ||
      isHrManager ||
      checkPermissionMatch(permissions, "HR_UPDATE") ||
      checkPermissionMatch(permissions, "EMPLOYEE_CREATE") ||
      checkPermissionMatch(permissions, "EMPLOYEE_UPDATE") ||
      checkPermissionMatch(permissions, "PAYROLL_CREATE");

    const canManageAttendance =
      canManageHr ||
      isHrOfficer ||
      checkPermissionMatch(permissions, "ATTENDANCE_UPDATE");

    const canApprovePayroll =
      isAdmin ||
      isHrManager ||
      checkPermissionMatch(permissions, "PAYROLL_APPROVE") ||
      checkPermissionMatch(permissions, "PAYROLL_DISBURSE");

    return {
      isAdmin,
      isHrManager,
      isHrOfficer,
      canViewHr,
      canManageHr,
      canManageAttendance,
      canApprovePayroll,
    };
  }, [permissions, roles]);
}
