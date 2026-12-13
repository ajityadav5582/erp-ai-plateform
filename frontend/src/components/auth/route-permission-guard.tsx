"use client";

import * as React from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { ShieldAlert, ArrowLeft } from "lucide-react";
import { useAppSelector } from "@/store/hooks";
import { checkPermissionMatch } from "@/hooks/use-permission";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from "@/components/ui/card";

const ADMIN_ROLES = new Set(["SUPER_ADMIN", "TENANT_ADMIN", "OWNER", "ADMIN"]);

interface RouteRule {
  prefix: string;
  permission: string;
}

const ROUTE_PERMISSION_MAP: RouteRule[] = [
  // Master Data & Inventory
  { prefix: "/items", permission: "PRODUCT_VIEW" },
  { prefix: "/categories", permission: "PRODUCT_CATEGORY_VIEW" },
  { prefix: "/brands", permission: "BRAND_VIEW" },
  { prefix: "/units", permission: "UNIT_VIEW" },
  { prefix: "/warehouses", permission: "WAREHOUSE_VIEW" },
  { prefix: "/suppliers", permission: "VENDOR_VIEW" },
  { prefix: "/stock", permission: "INVENTORY_VIEW" },

  // Procurement
  { prefix: "/purchase-requisitions", permission: "PR_VIEW" },
  { prefix: "/purchase-orders", permission: "PURCHASE_ORDER_VIEW" },
  { prefix: "/goods-receipts", permission: "GOODS_RECEIPT_VIEW" },
  { prefix: "/purchase-invoices", permission: "PURCHASE_INVOICE_VIEW" },
  { prefix: "/purchase-returns", permission: "PURCHASE_INVOICE_VIEW" },
  { prefix: "/supplier-payments", permission: "SUPPLIER_PAYMENT_VIEW" },
  { prefix: "/procurement", permission: "PR_VIEW" },

  // Sales
  { prefix: "/sales-quotations", permission: "CUSTOMER_VIEW" },
  { prefix: "/sales-orders", permission: "CUSTOMER_VIEW" },
  { prefix: "/deliveries", permission: "CUSTOMER_VIEW" },
  { prefix: "/sales-invoices", permission: "CUSTOMER_VIEW" },
  { prefix: "/sales-returns", permission: "CUSTOMER_VIEW" },
  { prefix: "/customer-receipts", permission: "CUSTOMER_VIEW" },
  { prefix: "/customers", permission: "CUSTOMER_VIEW" },
  { prefix: "/sales-register", permission: "CUSTOMER_VIEW" },

  // POS
  { prefix: "/pos", permission: "POS_SCAN" },

  // Finance
  { prefix: "/finance", permission: "FINANCE_VIEW" },

  // Reports
  { prefix: "/reports", permission: "REPORT_VIEW" },

  // Administrations & Identity
  { prefix: "/users", permission: "USER_VIEW" },
  { prefix: "/administrations/users", permission: "USER_VIEW" },
  { prefix: "/roles", permission: "ROLE_VIEW" },
  { prefix: "/administrations/roles", permission: "ROLE_VIEW" },
  { prefix: "/branches", permission: "BRANCH_VIEW" },
  { prefix: "/administrations/branches", permission: "BRANCH_VIEW" },
  { prefix: "/departments", permission: "DEPARTMENT_VIEW" },
  { prefix: "/administrations/departments", permission: "DEPARTMENT_VIEW" },
  { prefix: "/permissions", permission: "PERMISSION_VIEW" },
  { prefix: "/administrations/permissions", permission: "PERMISSION_VIEW" },
  { prefix: "/administrations/company-settings", permission: "COMPANY_UPDATE" },
  { prefix: "/administrations/ird-sync-monitor", permission: "COMPANY_VIEW" },
  { prefix: "/companies", permission: "COMPANY_VIEW" },
];

export function RoutePermissionGuard({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const userPermissions = useAppSelector((state) => state.auth.user?.permissions ?? []);
  const userRoles = useAppSelector((state) => state.auth.user?.roles ?? []);

  const isAdmin = React.useMemo(() => {
    return userRoles.some((role) => ADMIN_ROLES.has(role));
  }, [userRoles]);

  const matchedRule = React.useMemo(() => {
    if (!pathname) return null;
    return ROUTE_PERMISSION_MAP.find((rule) => {
      return pathname === rule.prefix || pathname.startsWith(rule.prefix + "/");
    }) ?? null;
  }, [pathname]);

  const isAllowed = React.useMemo(() => {
    if (isAdmin) return true;
    if (!matchedRule) return true;
    return checkPermissionMatch(userPermissions, matchedRule.permission);
  }, [isAdmin, matchedRule, userPermissions]);

  if (!isAllowed && matchedRule) {
    return (
      <div className="flex min-h-[70vh] items-center justify-center p-4">
        <Card className="max-w-md w-full border-border/80 shadow-md">
          <CardHeader className="text-center pb-2">
            <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-destructive/10 text-destructive mb-3">
              <ShieldAlert className="h-7 w-7" />
            </div>
            <CardTitle className="text-xl font-bold tracking-tight">Access Restricted</CardTitle>
            <CardDescription className="text-sm text-muted-foreground mt-1.5">
              Your role does not grant permission to access this page. Please contact your system administrator if you believe this is an error.
            </CardDescription>
          </CardHeader>
          <CardContent className="pt-2 pb-4 text-center">
            <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-md bg-muted text-xs font-mono text-muted-foreground">
              <span>Required:</span>
              <span className="font-semibold text-foreground">{matchedRule.permission}</span>
            </div>
          </CardContent>
          <CardFooter className="flex justify-center pt-2">
            <Button asChild variant="default" className="gap-2">
              <Link href="/">
                <ArrowLeft className="h-4 w-4" />
                Return to Dashboard
              </Link>
            </Button>
          </CardFooter>
        </Card>
      </div>
    );
  }

  return <>{children}</>;
}

