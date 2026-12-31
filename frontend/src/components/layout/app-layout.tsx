"use client";

import * as React from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { Building2, ChevronDown, Lock, Menu, X } from "lucide-react";
import { SiteFooter } from "@/components/layout/site-footer";
import { Breadcrumb } from "@/components/layout/breadcrumb";
import { NotificationArea } from "@/components/layout/notification-area";
import { UserMenu } from "@/components/layout/user-menu";
import { Button } from "@/components/ui/button";
import {
  Sidebar,
  SidebarContent,
  SidebarFooter,
  SidebarGroup,
  SidebarGroupContent,
  SidebarGroupLabel,
  SidebarHeader,
  SidebarMenu,
  SidebarMenuButton,
  SidebarMenuItem,
  SidebarMenuSub,
  SidebarMenuSubButton,
  SidebarMenuSubItem,
  SidebarProvider,
  SidebarRail,
  SidebarTrigger,
  useSidebar,
} from "@/components/ui/sidebar";
import { Separator } from "@/components/ui/separator";
import { ThemeToggle } from "@/components/theme-toggle";
import { BranchSwitcher } from "@/components/common/branch-switcher";
import { siteConfig } from "@/config/site";
import {
  CompanyProvider,
  ACTIVE_FISCAL_SELECTION_CHANGED_EVENT,
  ACTIVE_FISCAL_SELECTION_STORAGE_KEY,
  clearActiveFiscalSelection,
  readActiveFiscalSelection,
} from "@/config/company-context";
import type { ActiveFiscalSelection } from "@/config/company-context";
import { useGetCompaniesQuery, useGetCompanyFiscalYearsQuery } from "@/services/company.service";
import { api } from "@/services/api";
import { clearAuthCookies } from "@/lib/auth";
import { clearTokenSnapshot } from "@/services/token-store";
import { logout as logoutAction } from "@/store/slices/auth.slice";
import { clearBranchSelection, fetchMyBranches, resetBranchState, restoreBranchSelection, wipeBranchSession } from "@/store/slices/branch.slice";
import { useAppDispatch } from "@/store/hooks";
import { store } from "@/store";
import { useAuthContext } from "@/components/providers/auth-provider";
import type { BusinessType } from "@/services/company.service";
import { useGetProcurementMenuQuery, getProcurementIcon } from "@/services/procurement-menu.service";
import { useGetSalesMenuQuery, getSalesIcon } from "@/services/sales-menu.service";
import { useGetPosMenuQuery, getPosIcon } from "@/services/pos-menu.service";
import { cn } from "@/lib/utils";
import { useAppSelector } from "@/store/hooks";
import { useIsAdmin, usePermissionChecker } from "@/hooks/use-permission";

const PETROL_PUMP_ROUTES_ENABLED =
  process.env.NEXT_PUBLIC_ENABLE_PETROL_PUMP === "true";

function getQueryHttpStatus(error: unknown): number | undefined {
  if (!error || typeof error !== "object") return undefined;
  const candidate = error as {
    status?: number | string;
    originalStatus?: number | string;
    response?: { status?: number };
  };
  const raw = candidate.status ?? candidate.originalStatus ?? candidate.response?.status;
  return typeof raw === "number" ? raw : undefined;
}

interface NavSubItem {
  title: string;
  href: string;
  icon?: React.ComponentType<{ className?: string }>;
  /** Permission code required to see this nav item. */
  requiredPermission?: string;
  /** Optional business types allowed to see this item (omitted = all verticals). */
  businessTypes?: BusinessType[];
  /** Optional feature-flag gate for vertical modules under rollout. */
  featureEnabled?: boolean;
}

interface NavItem {
  title: string;
  href?: string;
  prefetch?: boolean;
  icon?: React.ComponentType<{ className?: string }>;
  isActive?: boolean;
  children?: NavSubItem[];
  /** Permission code required to see this nav item. */
  requiredPermission?: string;
  /** Optional business types allowed to see this section (omitted = all verticals). */
  businessTypes?: BusinessType[];
  /** Optional feature-flag gate for vertical modules under rollout. */
  featureEnabled?: boolean;
}

const navigation: NavItem[] = [
  {
    title: "Dashboard",
    href: "/",
    requiredPermission: undefined, // Always visible
    icon: ({ className }) => (
      <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <rect x="3" y="3" width="7" height="7" />
        <rect x="14" y="3" width="7" height="7" />
        <rect x="14" y="14" width="7" height="7" />
        <rect x="3" y="14" width="7" height="7" />
      </svg>
    ),
  },
  {
    title: "Master Data",
    requiredPermission: undefined, // Controlled by children permissions
    icon: ({ className }) => (
      <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <ellipse cx="12" cy="5" rx="9" ry="3" />
        <path d="M21 12c0 1.66-4 3-9 3s-9-1.34-9-3" />
        <path d="M3 5v14c0 1.66 4 3 9 3s9-1.34 9-3V5" />
      </svg>
    ),
    children: [
      {
        title: "Items",
        href: "/items",
        requiredPermission: "PRODUCT_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16z" />
            <polyline points="3.27 6.96 12 12.01 20.73 6.96" />
            <line x1="12" y1="22.08" x2="12" y2="12" />
          </svg>
        ),
      },
      {
        title: "Categories",
        href: "/categories",
        requiredPermission: "PRODUCT_CATEGORY_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M20.59 13.41l-7.17 7.17a2 2 0 0 1-2.83 0L2 12V2l10-2l10 2z" />
            <path d="M6 10h.01" />
            <path d="M10 10h.01" />
            <path d="M14 10h.01" />
            <path d="M18 10h.01" />
          </svg>
        ),
      },
      {
        title: "Brands",
        href: "/brands",
        requiredPermission: "BRAND_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M12 2H2v10l9.29 9.29c.94.94 2.48.94 3.42 0l6.58-6.58c.94-.94.94-2.48 0-3.42L12 2Z" />
            <circle cx="7" cy="7" r="1.5" />
          </svg>
        ),
      },
      {
        title: "Units",
        href: "/units",
        requiredPermission: "UNIT_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M3.5 3.5 L20.5 20.5 L20.5 9 L9 20.5 Z" />
            <path d="M15 4 L20 9" />
            <path d="M4 15 L9 20" />
          </svg>
        ),
      },
      {
        title: "Warehouses",
        href: "/warehouses",
        requiredPermission: "WAREHOUSE_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M2 20a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V8l-7 5V8l-7 5V4a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z" />
            <path d="M6 10h4" />
            <path d="M14 10h4" />
            <path d="M6 14h4" />
            <path d="M14 14h4" />
          </svg>
        ),
      },
      {
        title: "Suppliers",
        href: "/suppliers",
        requiredPermission: "VENDOR_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M1 3h15v13H1z" />
            <path d="M16 8h4l3 3v5h-7V8z" />
            <circle cx="5.5" cy="18.5" r="2.5" />
            <circle cx="18.5" cy="18.5" r="2.5" />
          </svg>
        ),
      },
    ],
  },
  {
    title: "Inventory",
    requiredPermission: "INVENTORY_VIEW",
    icon: ({ className }) => (
      <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <path d="M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16z" />
        <polyline points="3.27 6.96 12 12.01 20.73 6.96" />
        <line x1="12" y1="22.08" x2="12" y2="12" />
      </svg>
    ),
    children: [
      {
        title: "Stock on Hand",
        href: "/stock",
        requiredPermission: "INVENTORY_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M5 8h14l-1 12H6L5 8z" />
            <path d="M9 8V6a3 3 0 0 1 6 0v2" />
          </svg>
        ),
      },
      {
        title: "Stock Ledger",
        href: "/stock/ledger",
        requiredPermission: "INVENTORY_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M8 6h13" />
            <path d="M8 12h13" />
            <path d="M8 18h13" />
            <path d="M3 6h.01" />
            <path d="M3 12h.01" />
            <path d="M3 18h.01" />
          </svg>
        ),
      },
      {
        title: "Movement Summary",
        href: "/stock/summary",
        requiredPermission: "INVENTORY_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <line x1="18" y1="20" x2="18" y2="10" />
            <line x1="12" y1="20" x2="12" y2="4" />
            <line x1="6" y1="20" x2="6" y2="14" />
          </svg>
        ),
      },
      {
        title: "Stock Adjustments",
        href: "/stock/adjustments",
        requiredPermission: "INVENTORY_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7" />
            <path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z" />
          </svg>
        ),
      },
      {
        title: "Stock Transfers",
        href: "/stock/transfers",
        requiredPermission: "INVENTORY_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M8 3 4 7l4 4" />
            <path d="M4 7h16" />
            <path d="m16 21 4-4-4-4" />
            <path d="M20 17H4" />
          </svg>
        ),
      },
      {
        title: "Low Stock",
        href: "/stock/low-stock",
        requiredPermission: "INVENTORY_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M10.29 3.86 1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z" />
            <line x1="12" y1="9" x2="12" y2="13" />
            <line x1="12" y1="17" x2="12.01" y2="17" />
          </svg>
        ),
      },
      {
        title: "Stock Valuation",
        href: "/stock/valuation",
        requiredPermission: "INVENTORY_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <circle cx="12" cy="12" r="9" />
            <path d="M12 7v10" />
            <path d="M9.5 9.5h5" />
            <path d="M9.5 14.5h5" />
          </svg>
        ),
      },
      {
        title: "Negative Stock",
        href: "/stock/negative",
        requiredPermission: "INVENTORY_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <polyline points="23 18 13.5 8.5 8.5 13.5 1 6" />
            <polyline points="17 18 23 18 23 12" />
          </svg>
        ),
      },
      {
        title: "Stock Aging",
        href: "/stock/aging",
        requiredPermission: "INVENTORY_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <circle cx="12" cy="12" r="9" />
            <polyline points="12 7 12 12 15.5 14" />
          </svg>
        ),
      },
      {
        title: "Batches & Expiry",
        href: "/stock/batches",
        requiredPermission: "INVENTORY_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <rect x="3" y="4" width="18" height="18" rx="2" />
            <path d="M16 2v4" />
            <path d="M8 2v4" />
            <path d="M3 10h18" />
          </svg>
        ),
      },
      {
        title: "Serial Numbers",
        href: "/stock/serials",
        requiredPermission: "INVENTORY_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M4 7V4h16v3" />
            <path d="M9 20h6" />
            <path d="M12 4v16" />
          </svg>
        ),
      },
      {
        title: "Kitchen Wastage",
        href: "/stock/wastage",
        requiredPermission: "INVENTORY_VIEW",
        businessTypes: ["RESTAURANT", "CAFE", "HOTEL"],
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M6 2L3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4z" />
            <line x1="3" y1="6" x2="21" y2="6" />
            <path d="M16 21a5 5 0 0 1 1-9.9V7a5 5 0 0 0-10 0v4.1A5 5 0 0 1 8 21" />
          </svg>
        ),
      },
      {
        title: "Batch Prep",
        href: "/stock/batch-prep",
        requiredPermission: "INVENTORY_VIEW",
        businessTypes: ["RESTAURANT", "CAFE", "HOTEL"],
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M12 2L2 7l10 5 10-5-10-5z" />
            <path d="M2 17l10 5 10-5" />
            <path d="M2 12l10 5 10-5" />
          </svg>
        ),
      },
      {
        title: "TvA Variance Report",
        href: "/stock/tva-variance",
        requiredPermission: "INVENTORY_VIEW",
        businessTypes: ["RESTAURANT", "CAFE", "HOTEL"],
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <line x1="18" y1="20" x2="18" y2="10" />
            <line x1="12" y1="20" x2="12" y2="4" />
            <line x1="6" y1="20" x2="6" y2="14" />
          </svg>
        ),
      },
    ],
  },
  {
    title: "Fuel & Pump",
    businessTypes: ["PETROL_PUMP"],
    featureEnabled: PETROL_PUMP_ROUTES_ENABLED,
    icon: ({ className }) => (
      <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <path d="M3 22V6a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v16" />
        <path d="M15 10h2a2 2 0 0 1 2 2v6a2 2 0 0 0 2 2 2 2 0 0 0 2-2V9l-3-3" />
        <path d="M6 8h6v4H6z" />
      </svg>
    ),
    children: [
      {
        title: "Tanks & Nozzles",
        href: "/fuel/nozzles",
        requiredPermission: "INVENTORY_VIEW",
        businessTypes: ["PETROL_PUMP"],
        featureEnabled: PETROL_PUMP_ROUTES_ENABLED,
      },
      {
        title: "Tank Dips",
        href: "/fuel/tank-dips",
        requiredPermission: "INVENTORY_VIEW",
        businessTypes: ["PETROL_PUMP"],
        featureEnabled: PETROL_PUMP_ROUTES_ENABLED,
      },
      {
        title: "Meter Shifts",
        href: "/fuel/meter-shifts",
        requiredPermission: "POS_SESSION_VIEW",
        businessTypes: ["PETROL_PUMP"],
        featureEnabled: PETROL_PUMP_ROUTES_ENABLED,
      },
      {
        title: "Reports",
        href: "/fuel/reports",
        requiredPermission: "INVENTORY_VIEW",
        businessTypes: ["PETROL_PUMP"],
        featureEnabled: PETROL_PUMP_ROUTES_ENABLED,
      },
    ],
  },
  {
    title: "Procurement",
    requiredPermission: "PR_VIEW",
    icon: ({ className }) => (
      <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <circle cx="8" cy="21" r="1" />
        <circle cx="19" cy="21" r="1" />
        <path d="M2.05 2.05h2l2.66 12.42a2 2 0 0 0 2 1.58h9.78a2 2 0 0 0 1.95-1.57l1.65-7.43H5.12" />
      </svg>
    ),
    children: [
      {
        title: "Overview",
        href: "/procurement",
        requiredPermission: "PR_VIEW",
        icon: getProcurementIcon("layout-dashboard"),
      },
      {
        title: "Purchase Requisitions",
        href: "/purchase-requisitions",
        requiredPermission: "PR_VIEW",
        icon: getProcurementIcon("file-text"),
      },
      {
        title: "Purchase Orders",
        href: "/purchase-orders",
        requiredPermission: "PURCHASE_ORDER_VIEW",
        icon: getProcurementIcon("shopping-cart"),
      },
      {
        title: "Goods Receipts",
        href: "/goods-receipts",
        requiredPermission: "GOODS_RECEIPT_VIEW",
        icon: getProcurementIcon("truck"),
      },
      {
        title: "Purchase Invoices",
        href: "/purchase-invoices",
        requiredPermission: "PURCHASE_INVOICE_VIEW",
        icon: getProcurementIcon("file-invoice"),
      },
      {
        title: "Purchase Returns",
        href: "/purchase-returns",
        requiredPermission: "PURCHASE_INVOICE_VIEW",
        icon: getProcurementIcon("rotate-ccw"),
      },
      {
        title: "Supplier Payments",
        href: "/supplier-payments",
        requiredPermission: "SUPPLIER_PAYMENT_VIEW",
        icon: getProcurementIcon("credit-card"),
      },
      {
        title: "Workflow Configuration",
        href: "/workflow-configuration",
        requiredPermission: "PR_ADMIN",
        icon: getProcurementIcon("settings"),
      },
    ],
  },
  {
    title: "Sales",
    requiredPermission: "CUSTOMER_VIEW",
    icon: ({ className }) => (
      <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <line x1="12" y1="1" x2="12" y2="23" />
        <path d="M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6" />
      </svg>
    ),
    children: [
      {
        title: "Analytics Dashboard",
        href: "/pos",
        requiredPermission: "POS_SCAN",
        icon: getPosIcon("dashboard"),
      },
    ], // Expanded dynamically from /api/v1/pos/menu
  },
  {
    title: "POS",
    requiredPermission: "POS_SCAN",
    icon: ({ className }) => (
      <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <path d="M3 7V5a2 2 0 0 1 2-2h2" />
        <path d="M17 3h2a2 2 0 0 1 2 2v2" />
        <path d="M21 17v2a2 2 0 0 1-2 2h-2" />
        <path d="M7 21H5a2 2 0 0 1-2-2v-2" />
        <path d="M7 8h10" />
        <path d="M7 12h10" />
        <path d="M7 16h6" />
      </svg>
    ),
    children: [
      {
        title: "Analytics Dashboard",
        href: "/pos",
        requiredPermission: "POS_SCAN",
        icon: getPosIcon("dashboard"),
      },
    ], // Expanded dynamically from /api/v1/pos/menu
  },
  {
    title: "Manufacturing",
    href: "/manufacturing",
    prefetch: false,
    requiredPermission: "MANUFACTURING_VIEW",
    icon: ({ className }) => (
      <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <path d="M2 20a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V8l-7 5V8l-7 5V4a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z" />
      </svg>
    ),
  },
  {
    title: "Finance",
    requiredPermission: "FINANCE_VIEW",
    icon: ({ className }) => (
      <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <line x1="12" y1="1" x2="12" y2="23" />
        <path d="M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6" />
      </svg>
    ),
    children: [
      {
        title: "Chart of Accounts",
        href: "/finance/chart-of-accounts",
        requiredPermission: "FINANCE_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M3 3v18h18" />
            <path d="M7 16h8" />
            <path d="M7 11h12" />
            <path d="M7 6h5" />
          </svg>
        ),
      },
      {
        title: "Journal Vouchers",
        href: "/finance/vouchers",
        requiredPermission: "FINANCE_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
            <polyline points="14 2 14 8 20 8" />
            <line x1="16" y1="13" x2="8" y2="13" />
            <line x1="16" y1="17" x2="8" y2="17" />
            <polyline points="10 9 9 9 8 9" />
          </svg>
        ),
      },
      {
        title: "General Ledger",
        href: "/finance/ledger",
        requiredPermission: "FINANCE_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20" />
            <path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z" />
          </svg>
        ),
      },
      {
        title: "Bank Reconciliation",
        href: "/finance/reconciliation",
        requiredPermission: "FINANCE_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <line x1="3" y1="21" x2="21" y2="21" />
            <line x1="3" y1="10" x2="21" y2="10" />
            <polyline points="5 6 12 3 19 6" />
            <line x1="4" y1="10" x2="4" y2="21" />
            <line x1="20" y1="10" x2="20" y2="21" />
            <line x1="8" y1="14" x2="8" y2="17" />
            <line x1="12" y1="14" x2="12" y2="17" />
            <line x1="16" y1="14" x2="16" y2="17" />
          </svg>
        ),
      },
      {
        title: "PDC Register",
        href: "/finance/pdc",
        requiredPermission: "FINANCE_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <rect x="2" y="5" width="20" height="14" rx="2" />
            <line x1="2" y1="10" x2="22" y2="10" />
            <line x1="6" y1="15" x2="12" y2="15" />
          </svg>
        ),
      },
      {
        title: "Cheque Printing",
        href: "/finance/cheques",
        requiredPermission: "FINANCE_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <polyline points="6 9 6 2 18 2 18 9" />
            <path d="M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2" />
            <rect x="6" y="14" width="12" height="8" />
          </svg>
        ),
      },
      {
        title: "Loans & Borrowings",
        href: "/finance/loans",
        requiredPermission: "FINANCE_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <rect x="2" y="6" width="20" height="12" rx="2" />
            <circle cx="12" cy="12" r="2" />
            <path d="M6 12h.01M18 12h.01" />
          </svg>
        ),
      },
      {
        title: "Fixed Assets",
        href: "/finance/fixed-assets",
        requiredPermission: "FINANCE_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M3 21h18" />
            <path d="M5 21V7l7-4 7 4v14" />
            <path d="M9 21v-6h6v6" />
          </svg>
        ),
      },
      {
        title: "Financial Reports",
        href: "/finance/reports",
        requiredPermission: "FINANCE_REPORT",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <line x1="18" y1="20" x2="18" y2="10" />
            <line x1="12" y1="20" x2="12" y2="4" />
            <line x1="6" y1="20" x2="6" y2="14" />
          </svg>
        ),
      },
      {
        title: "Finance Settings",
        href: "/finance/config",
        requiredPermission: "FINANCE_UPDATE",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <circle cx="12" cy="12" r="3" />
            <path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 0 1 0 2.83 2 2 0 0 1-2.83 0l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-2 2 2 2 0 0 1-2-2v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 0 1-2.83 0 2 2 0 0 1 0-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1-2-2 2 2 0 0 1 2-2h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 0 1 0-2.83 2 2 0 0 1 2.83 0l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 2-2 2 2 0 0 1 2 2v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 0 1 2.83 0 2 2 0 0 1 0 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 2 2 2 2 0 0 1-2 2h-.09a1.65 1.65 0 0 0-1.51 1z" />
          </svg>
        ),
      },
    ],
  },
  {
    title: "HR & Payroll",
    requiredPermission: "HR_VIEW",
    icon: ({ className }) => (
      <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2" />
        <circle cx="9" cy="7" r="4" />
        <path d="M23 21v-2a4 4 0 0 0-3-3.87" />
        <path d="M16 3.13a4 4 0 0 1 0 7.75" />
      </svg>
    ),
    children: [
      {
        title: "Overview",
        href: "/hr",
        requiredPermission: "HR_VIEW",
      },
      {
        title: "Employees",
        href: "/hr/employees",
        requiredPermission: "HR_VIEW",
      },
      {
        title: "Attendance & Leave",
        href: "/hr/attendance",
        requiredPermission: "HR_VIEW",
      },
      {
        title: "Advances & Loans",
        href: "/hr/loans",
        requiredPermission: "HR_VIEW",
      },
      {
        title: "Payroll Runs",
        href: "/hr/payroll-runs",
        requiredPermission: "HR_VIEW",
      },
      {
        title: "Settings",
        href: "/hr/settings",
        requiredPermission: "HR_VIEW",
      },
    ],
  },
  {
    title: "Reports",
    requiredPermission: "REPORTING_VIEW",
    icon: ({ className }) => (
      <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <path d="M14.5 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7.5L14.5 2z" />
        <polyline points="14 2 14 8 20 8" />
        <line x1="16" y1="13" x2="8" y2="13" />
        <line x1="16" y1="17" x2="8" y2="17" />
        <line x1="10" y1="9" x2="8" y2="9" />
      </svg>
    ),
    children: [
      {
        title: "Reports Hub",
        href: "/reports",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <rect width="7" height="9" x="3" y="3" rx="1" />
            <rect width="7" height="5" x="14" y="3" rx="1" />
            <rect width="7" height="9" x="14" y="12" rx="1" />
            <rect width="7" height="5" x="3" y="16" rx="1" />
          </svg>
        ),
      },
      {
        title: "General Sales Register",
        href: "/reports/vat/sales-book?mode=general",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
            <polyline points="14 2 14 8 20 8" />
            <line x1="16" y1="13" x2="8" y2="13" />
            <line x1="16" y1="17" x2="8" y2="17" />
          </svg>
        ),
      },
      {
        title: "VAT Sales Book (Annex 5)",
        href: "/reports/vat/sales-book?mode=vat",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M4 2v20l2-1 2 1 2-1 2 1 2-1 2 1 2-1 2 1V2l-2 1-2-1-2 1-2-1-2 1-2-1-2 1-2-1Z" />
            <path d="M16 8h-6a2 2 0 1 0 0 4h4a2 2 0 1 1 0 4H8" />
            <path d="M12 6v2m0 8v2" />
          </svg>
        ),
      },
      {
        title: "Purchase Book (Annex 7)",
        href: "/reports/vat/purchase-book",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z" />
            <path d="M14 2v4a2 2 0 0 0 2 2h4" />
            <path d="M8 13h2" />
            <path d="M14 13h2" />
            <path d="M8 17h2" />
            <path d="M14 17h2" />
          </svg>
        ),
      },
      {
        title: "Credit Notes (Annex 9)",
        href: "/reports/vat/annex-9",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
            <polyline points="14 2 14 8 20 8" />
            <polyline points="12 18 15 15 12 12" />
          </svg>
        ),
      },
      {
        title: "Debit Notes (Annex 7)",
        href: "/reports/vat/annex-7",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
            <polyline points="14 2 14 8 20 8" />
            <polyline points="12 12 9 15 12 18" />
          </svg>
        ),
      },
      {
        title: "VAT Return (Annex 10)",
        href: "/reports/vat/annex-10",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="m16 16 3-8 3 8c-.87.65-1.92 1-3 1s-2.13-.35-3-1Z" />
            <path d="m2 16 3-8 3 8c-.87.65-1.92 1-3 1s-2.13-.35-3-1Z" />
            <path d="M7 21h10" />
            <path d="M12 3v18" />
            <path d="M3 7h2c2 0 5-1 7-2 2 1 5 2 7 2h2" />
          </svg>
        ),
      },
      {
        title: "VAT Summary (BS Month)",
        href: "/reports/tax/vat-summary",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <rect width="18" height="18" x="3" y="4" rx="2" ry="2" />
            <line x1="16" x2="16" y1="2" y2="6" />
            <line x1="8" x2="8" y1="2" y2="6" />
            <line x1="3" x2="21" y1="10" y2="10" />
            <path d="M8 14h.01" />
            <path d="M12 14h.01" />
            <path d="M16 14h.01" />
            <path d="M8 18h.01" />
            <path d="M12 18h.01" />
          </svg>
        ),
      },
      {
        title: "e-TDS Register (कर कट्टी)",
        href: "/reports/tax/tds-register",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <circle cx="12" cy="12" r="10" />
            <line x1="9.5" y1="9.5" x2="9.51" y2="9.5" strokeWidth="3" />
            <line x1="14.5" y1="14.5" x2="14.51" y2="14.5" strokeWidth="3" />
            <line x1="8" y1="16" x2="16" y2="8" />
          </svg>
        ),
      },
      {
        title: "IRD Audit Pack (रु १ लाख / अनुसूची-१३)",
        href: "/reports/tax/ird-audit",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M12 3v18" />
            <path d="m4 7 8-3 8 3" />
            <path d="m2 14 2-7 2 7a2 2 0 0 1-4 0Z" />
            <path d="m18 14 2-7 2 7a2 2 0 0 1-4 0Z" />
            <path d="M6 21h12" />
          </svg>
        ),
      },
      {
        title: "Aged Receivables (उधारो असुली)",
        href: "/reports/aging/receivables",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
            <circle cx="9" cy="7" r="4" />
            <polyline points="16 11 18 13 22 9" />
          </svg>
        ),
      },
      {
        title: "Aged Payables (साहु भुक्तानी)",
        href: "/reports/aging/payables",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <rect width="16" height="20" x="4" y="2" rx="2" />
            <line x1="8" x2="16" y1="6" y2="6" />
            <line x1="8" x2="16" y1="10" y2="10" />
            <line x1="8" x2="12" y1="14" y2="14" />
          </svg>
        ),
      },
      {
        title: "Sales Register (VAT-201)",
        href: "/sales-register",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <line x1="12" y1="20" x2="12" y2="10" />
            <line x1="18" y1="20" x2="18" y2="4" />
            <line x1="6" y1="20" x2="6" y2="16" />
          </svg>
        ),
      },
      {
        title: "POS Auditor & Dossier",
        href: "/pos/auditor",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10" />
            <path d="m9 12 2 2 4-4" />
          </svg>
        ),
      },
    ],
  },
  {
    title: "Administrations",
    requiredPermission: undefined, // Parent visibility controlled by children
    icon: ({ className }) => (
      <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <path d="M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.38a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z" />
        <circle cx="12" cy="12" r="3" />
      </svg>
    ),
    children: [
      {
        title: "Users",
        href: "/users",
        requiredPermission: "USER_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
            <circle cx="9" cy="7" r="4" />
            <path d="M22 21v-2a4 4 0 0 0-3-3.87" />
            <path d="M16 3.13a4 4 0 0 1 0 7.75" />
          </svg>
        ),
      },
      {
        title: "Branches",
        href: "/branches",
        requiredPermission: "BRANCH_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M2 20a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V8l-7 5V8l-7 5V4a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z" />
          </svg>
        ),
      },
      {
        title: "Roles",
        href: "/roles",
        requiredPermission: "ROLE_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z" />
          </svg>
        ),
      },
      {
        title: "Departments",
        href: "/departments",
        requiredPermission: "DEPARTMENT_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z" />
          </svg>
        ),
      },
      {
        title: "POS Company Setting",
        href: "/administrations/company-settings/pos",
        requiredPermission: undefined,
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M12 20h9" />
            <path d="M16.5 3.5a2.121 2.121 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z" />
          </svg>
        ),
      },
      {
        title: "Company Settings",
        href: "/administrations/company-settings/books",
        requiredPermission: "COMPANY_UPDATE",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <rect x="3" y="4" width="18" height="18" rx="2" ry="2" />
            <line x1="16" y1="2" x2="16" y2="6" />
            <line x1="8" y1="2" x2="8" y2="6" />
            <line x1="3" y1="10" x2="21" y2="10" />
          </svg>
        ),
      },
      {
        title: "Payment Gateways",
        href: "/administrations/company-settings/payments",
        requiredPermission: "COMPANY_UPDATE",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <rect x="2" y="5" width="20" height="14" rx="2" />
            <line x1="2" y1="10" x2="22" y2="10" />
          </svg>
        ),
      },
      {
        title: "Invoice Design",
        href: "/settings/invoice-design",
        requiredPermission: undefined,
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
            <polyline points="14 2 14 8 20 8" />
            <line x1="16" y1="13" x2="8" y2="13" />
            <line x1="16" y1="17" x2="8" y2="17" />
            <polyline points="10 9 9 9 8 9" />
          </svg>
        ),
      },
      {
        title: "Permissions",
        href: "/permissions",
        requiredPermission: "PERMISSION_VIEW",
        icon: ({ className }) => (
          <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <rect x="3" y="11" width="18" height="11" rx="2" ry="2" />
            <path d="M7 11V7a5 5 0 0 1 10 0v4" />
          </svg>
        ),
      },
    ],
  },
];

const CollapsibleNavItem = React.memo(function CollapsibleNavItem({
  item,
  pathname,
  onNavigate,
}: {
  item: NavItem;
  pathname: string;
  onNavigate?: () => void;
}) {
  const isChildActive = React.useMemo(() => {
    return (
      item.children?.some((child) => {
        const childPath = child.href.split("?")[0];
        if (childPath === "/companies") {
          return pathname === "/companies";
        }
        return pathname === childPath || pathname.startsWith(childPath + "/");
      }) ?? false
    );
  }, [item.children, pathname]);

  const [isOpen, setIsOpen] = React.useState(isChildActive);

  React.useEffect(() => {
    if (isChildActive) {
      setIsOpen(true);
    }
  }, [isChildActive]);

  return (
    <SidebarMenuItem>
      <SidebarMenuButton
        onClick={() => setIsOpen((prev) => !prev)}
        isActive={isChildActive}
        tooltip={item.title}
      >
        {item.icon && <item.icon className="h-4 w-4" />}
        <span className="flex-1">{item.title}</span>
        <ChevronDown
          className={cn(
            "h-4 w-4 shrink-0 transition-transform duration-200 group-data-[collapsible=icon]:hidden",
            isOpen && "rotate-180"
          )}
        />
      </SidebarMenuButton>

      {isOpen && item.children && (
        <SidebarMenuSub>
          {item.children.map((child) => {
            const childPath = child.href.split("?")[0];
            const isSubActive =
              childPath === "/pos" || childPath === "/reports" || childPath === "/companies" || childPath === "/hr"
                ? pathname === childPath
                : pathname === childPath || pathname.startsWith(childPath + "/");
            return (
              <SidebarMenuSubItem key={child.href}>
                <SidebarMenuSubButton asChild isActive={isSubActive}>
                  <Link href={child.href} onClick={onNavigate}>
                    {child.icon && <child.icon className="h-3.5 w-3.5" />}
                    <span>{child.title}</span>
                  </Link>
                </SidebarMenuSubButton>
              </SidebarMenuSubItem>
            );
          })}
        </SidebarMenuSub>
      )}
    </SidebarMenuItem>
  );
});

const AppSidebar = React.memo(function AppSidebar({
  selection,
}: {
  selection: ActiveFiscalSelection;
}) {
  const pathname = usePathname();
  const { isMobile, setOpenMobile } = useSidebar();

  const closeMobileSidebar = React.useCallback(() => {
    if (isMobile) {
      setOpenMobile(false);
    }
  }, [isMobile, setOpenMobile]);

  // Auto-close the mobile drawer whenever navigation finishes to a new route.
  React.useEffect(() => {
    if (isMobile) {
      setOpenMobile(false);
    }
  }, [pathname, isMobile, setOpenMobile]);

  const isModuleEnabled = React.useCallback(
    (moduleName: string) => {
      const activeModules = selection?.enabledModules;
      if (!activeModules || activeModules.length === 0) return true;
      return activeModules.includes(moduleName);
    },
    [selection?.enabledModules]
  );

  const isProcurementEnabled = isModuleEnabled("PROCUREMENT");
  const isSalesEnabled = isModuleEnabled("SALES");
  const isPosEnabled = isModuleEnabled("POS");

  const { data: procurementMenu } = useGetProcurementMenuQuery(undefined, {
    skip: !selection || !isProcurementEnabled,
  });
  const { data: salesMenu } = useGetSalesMenuQuery(undefined, {
    skip: !selection || !isSalesEnabled,
  });
  const { data: posMenu } = useGetPosMenuQuery(undefined, {
    skip: !selection || !isPosEnabled,
  });
  const { hasPermission } = usePermissionChecker();

  const activeBusinessType = selection?.businessType ?? null;

  const isNavEntryVisible = React.useCallback(
    (entry: { requiredPermission?: string; businessTypes?: BusinessType[]; featureEnabled?: boolean }) => {
      if (entry.featureEnabled === false) return false;
      if (entry.businessTypes && entry.businessTypes.length > 0) {
        if (!activeBusinessType || !entry.businessTypes.includes(activeBusinessType)) {
          return false;
        }
      }
      return hasPermission(entry.requiredPermission);
    },
    [activeBusinessType, hasPermission]
  );

  // Filter navigation items based on user permissions, business type verticals, and company module subscriptions
  const filteredNavigation = React.useMemo(() => {
    return navigation
      .filter((item) => {
        if (item.featureEnabled === false) return false;
        if (item.businessTypes && item.businessTypes.length > 0) {
          if (!activeBusinessType || !item.businessTypes.includes(activeBusinessType)) {
            return false;
          }
        }
        // Modular Monolith configuration wrapping: hide unsubscribed modules
        if (item.title === "POS" && !isModuleEnabled("POS")) return false;
        if (item.title === "Sales" && !isModuleEnabled("SALES")) return false;
        if (item.title === "Procurement" && !isModuleEnabled("PROCUREMENT")) return false;
        if (
          (item.title === "Inventory" ||
            item.title === "Master Data" ||
            item.title === "Items" ||
            item.title === "Warehouses" ||
            item.title === "Units" ||
            item.title === "Brands") &&
          !isModuleEnabled("INVENTORY")
        ) {
          return false;
        }
        if (item.title === "Finance" && !isModuleEnabled("FINANCE")) return false;

        // Leaf items: check required permission directly
        if (!item.children || item.children.length === 0) {
          return hasPermission(item.requiredPermission);
        }

        // For parent items with children: show only if at least one child is accessible
        return item.children.some((child) => isNavEntryVisible(child));
      })
      .map((item) => {
        if (!item.children) return item;
        return {
          ...item,
          children: item.children.filter((child) => isNavEntryVisible(child)),
        };
      });
  }, [activeBusinessType, hasPermission, isModuleEnabled, isNavEntryVisible]);

  const isRestaurantOrHospitality = React.useMemo(() => {
    const bt = selection?.businessType;
    return bt === "RESTAURANT" || bt === "CAFE" || bt === "HOTEL";
  }, [selection?.businessType]);

  // Build dynamic navigation with procurement, sales, and pos menus from backend, then prune empty parents
  const dynamicNavigation = React.useMemo(() => {
    return filteredNavigation
      .map((item) => {
        let children = item.children;
        if (item.title === "Administrations" || item.title === "Administration") {
          children = children
            ?.filter((child) => {
              if (child.href === "/administrations/company-settings/pos") {
                return isRestaurantOrHospitality;
              }
              return hasPermission(child.requiredPermission);
            })
            .map((child) => {
              if (child.href === "/administrations/company-settings/books") {
                return {
                  ...child,
                  href: selection?.companyId
                    ? `/companies/${selection.companyId}/settings?tab=books`
                    : "/companies",
                };
              }
              return child;
            });
        } else if (item.title === "Procurement" && procurementMenu?.items) {
          children = procurementMenu.items
            .map((menuItem) => ({
              title: menuItem.title,
              href: menuItem.href,
              icon: getProcurementIcon(menuItem.icon),
              requiredPermission: menuItem.permission,
            }))
            .filter((child) => hasPermission(child.requiredPermission));
        } else if (item.title === "Sales" && salesMenu?.items) {
          children = salesMenu.items
            .map((menuItem) => ({
              title: menuItem.title,
              href: menuItem.href,
              icon: getSalesIcon(menuItem.icon),
              requiredPermission: menuItem.permission,
            }))
            .filter((child) => hasPermission(child.requiredPermission));
        } else if (item.title === "POS" && posMenu?.items) {
          const filteredPosItems = posMenu.items.filter((menuItem) => {
            if (isRestaurantOrHospitality) {
              // For hospitality/restaurant: show Restaurant Terminal, omit duplicate generic Terminal
              return menuItem.href !== "/pos/terminal";
            }
            // For retail/grocery/general: show generic Terminal, omit Restaurant Terminal
            return menuItem.href !== "/pos/restaurant";
          });

          children = filteredPosItems
            .map((menuItem) => ({
              title: menuItem.title,
              href: menuItem.href,
              icon: getPosIcon(menuItem.icon),
              requiredPermission: menuItem.permission,
            }))
            .filter((child) => hasPermission(child.requiredPermission));
        } else if (item.title === "Reports") {
          const isVatRegistered = selection?.vatRegistered !== false;
          children = children?.filter((child) => {
            if (!isVatRegistered) {
              // For PAN-only companies, hide statutory VAT-only reports
              const isStatutoryVatReport =
                child.href === "/reports/vat/sales-book?mode=vat" ||
                child.href === "/reports/vat/purchase-book" ||
                child.href === "/reports/vat/annex-9" ||
                child.href === "/reports/vat/annex-7" ||
                child.href === "/reports/vat/annex-10" ||
                child.href === "/reports/tax/vat-summary" ||
                child.href === "/sales-register";
              if (isStatutoryVatReport) return false;
            } else {
              // For VAT-registered companies, hide the separate non-VAT sales register entry from sidebar
              if (child.href === "/reports/vat/sales-book?mode=general") {
                return false;
              }
            }
            return true;
          });
        }

        // Parent item with children: if all children were pruned, prune the parent completely
        if (item.children) {
          if (!children || children.length === 0) {
            return null;
          }
          return {
            ...item,
            children,
          };
        }

        // Leaf item: prune if user lacks the required permission
        if (item.requiredPermission && !hasPermission(item.requiredPermission)) {
          return null;
        }

        return item;
      })
      .filter((item): item is NavItem => item !== null);
  }, [filteredNavigation, procurementMenu, salesMenu, posMenu, isRestaurantOrHospitality, hasPermission, selection.companyId, selection?.vatRegistered]);

  return (
    <Sidebar collapsible="icon" variant="inset">
      <SidebarHeader>
        <div className="flex items-center justify-between gap-2 px-2 py-1.5">
          <div className="flex min-w-0 items-center gap-2">
            <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-md bg-primary text-primary-foreground">
              <span className="text-sm font-bold">E</span>
            </div>
            <span className="truncate text-sm font-semibold group-data-[collapsible=icon]:hidden">
              {siteConfig.shortName}
            </span>
          </div>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            onClick={closeMobileSidebar}
            className="size-8 shrink-0 text-sidebar-foreground/80 hover:bg-sidebar-accent hover:text-sidebar-accent-foreground md:hidden"
            aria-label="Close navigation menu"
          >
            <X className="size-4" />
          </Button>
        </div>
        <Link
          href={`/companies/${selection.companyId}/fiscal-years`}
          onClick={closeMobileSidebar}
          className="group-data-[collapsible=icon]:hidden mx-2 mt-2 flex min-w-0 flex-col border-t border-sidebar-border px-1 pt-3 transition-colors hover:text-white"
          title={`${selection.companyName} · ${selection.fiscalYearName}`}
        >
          <span className="truncate text-sm font-semibold">{selection.companyName}</span>
          <span className="mt-0.5 truncate text-xs text-sidebar-foreground/70">{selection.fiscalYearName} · click to switch</span>
        </Link>
      </SidebarHeader>

      <SidebarContent>
        <SidebarGroup>
          <SidebarGroupLabel>Platform</SidebarGroupLabel>
          <SidebarGroupContent>
            <SidebarMenu>
              {dynamicNavigation.map((item) => {
                if (item.children) {
                  return (
                    <CollapsibleNavItem
                      key={item.title}
                      item={item}
                      pathname={pathname}
                      onNavigate={closeMobileSidebar}
                    />
                  );
                }
                const isActive = pathname === item.href;
                return (
                  <SidebarMenuItem key={item.href}>
                    <SidebarMenuButton asChild isActive={isActive} tooltip={item.title}>
                      <Link href={item.href!} prefetch={item.prefetch} onClick={closeMobileSidebar}>
                        {item.icon && <item.icon className="h-4 w-4" />}
                        <span>{item.title}</span>
                      </Link>
                    </SidebarMenuButton>
                  </SidebarMenuItem>
                );
              })}
            </SidebarMenu>
          </SidebarGroupContent>
        </SidebarGroup>
      </SidebarContent>

      <SidebarFooter>
        <div className="p-2 text-xs text-muted-foreground group-data-[collapsible=icon]:hidden">
          <p>&copy; {new Date().getFullYear()} {siteConfig.name}</p>
        </div>
      </SidebarFooter>

      <SidebarRail />
    </Sidebar>
  );
});

interface AppLayoutProps {
  children: React.ReactNode;
  breadcrumbs?: { label: string; href?: string }[];
  className?: string;
  /** When true, renders only the children without the app shell (sidebar, header, footer). */
  noShell?: boolean;
}

function readPendingUrlCompanySelection(): { companyId: number; fiscalYearId: number } | null {
  if (typeof window === "undefined") return null;
  try {
    const params = new URLSearchParams(window.location.search);
    const companyId = Number(params.get("companyId"));
    const fiscalYearId = Number(params.get("fiscalYearId"));
    if (
      Number.isInteger(companyId) &&
      companyId > 0 &&
      Number.isInteger(fiscalYearId) &&
      fiscalYearId > 0
    ) {
      return { companyId, fiscalYearId };
    }
    return null;
  } catch {
    return null;
  }
}

function stripCompanySelectionParamsFromUrl(): void {
  if (typeof window === "undefined") return;
  try {
    const url = new URL(window.location.href);
    if (!url.searchParams.has("companyId") && !url.searchParams.has("fiscalYearId")) {
      return;
    }
    url.searchParams.delete("companyId");
    url.searchParams.delete("fiscalYearId");
    const nextSearch = url.searchParams.toString();
    const cleanUrl = `${url.pathname}${nextSearch ? `?${nextSearch}` : ""}${url.hash}`;
    window.history.replaceState(null, "", cleanUrl);
  } catch {
    // Ignore history API errors.
  }
}

export function AppLayout({ children, breadcrumbs, className, noShell }: AppLayoutProps) {
  const pathname = usePathname();
  const router = useRouter();
  const dispatch = useAppDispatch();
  const isAuthPage =
    pathname === "/login" ||
    pathname.startsWith("/register") ||
    pathname.startsWith("/forgot-password") ||
    pathname.startsWith("/reset-password");
  const isCompanySetupPage = pathname === "/companies" || pathname.startsWith("/companies/");
  const isPosPage = pathname.startsWith("/pos/restaurant") || pathname.startsWith("/pos/terminal");
  const { isInitialized, isAuthenticated } = useAuthContext();
  const isAuthReady = isInitialized;
  const [isPosKiosk, setIsPosKiosk] = React.useState(false);

  React.useEffect(() => {
    if (!isPosPage) {
      setIsPosKiosk(false);
      return;
    }
    const checkKiosk = () => {
      const saved = typeof window !== "undefined" ? localStorage.getItem("pos_restaurant_fullscreen") : null;
      setIsPosKiosk(saved === "true");
    };
    checkKiosk();

    const handleKioskEvent = (e: Event) => {
      const customEvent = e as CustomEvent<{ isFullscreen: boolean }>;
      setIsPosKiosk(Boolean(customEvent.detail?.isFullscreen));
    };
    window.addEventListener("pos:fullscreen-change", handleKioskEvent);
    return () => {
      window.removeEventListener("pos:fullscreen-change", handleKioskEvent);
    };
  }, [isPosPage]);
  const [mounted, setMounted] = React.useState(false);
  const [activeFiscalSelection, setActiveFiscalSelection] = React.useState<ActiveFiscalSelection | null>(null);
  const [storageSyncTick, setStorageSyncTick] = React.useState(0);
  const authRedirectTriggeredRef = React.useRef(false);
  const companyRedirectTriggeredRef = React.useRef(false);

  React.useEffect(() => {
    setMounted(true);
  }, []);

  const shouldResolveCompanies = isAuthenticated && isAuthReady && !isAuthPage && !isCompanySetupPage;
  const shouldResolveFiscalYears = isAuthenticated && activeFiscalSelection !== null && !isAuthPage && !isCompanySetupPage;

  const {
    data: contextCompanies = [],
    isSuccess: isCompaniesSuccess,
    isFetching: isCompaniesFetching,
    isError: isCompaniesError,
    error: companiesError,
  } = useGetCompaniesQuery(undefined, {
    skip: !shouldResolveCompanies,
    refetchOnMountOrArgChange: false,
  });
  const {
    data: contextFiscalYears = [],
    isError: isFiscalYearsError,
    error: fiscalYearsError,
  } = useGetCompanyFiscalYearsQuery(
    activeFiscalSelection?.companyId ?? 0,
    {
      skip: !shouldResolveFiscalYears,
      refetchOnMountOrArgChange: true,
    }
  );

  const companiesStatus = isCompaniesError ? getQueryHttpStatus(companiesError) : undefined;
  const fiscalYearsStatus = isFiscalYearsError ? getQueryHttpStatus(fiscalYearsError) : undefined;
  const hasContextCompany =
    Array.isArray(contextCompanies) &&
    activeFiscalSelection !== null &&
    contextCompanies.some((c) => Number(c.id) === Number(activeFiscalSelection.companyId));
  const isStaleCompanySelection =
    activeFiscalSelection !== null &&
    ((isCompaniesSuccess &&
      !isCompaniesFetching &&
      (!Array.isArray(contextCompanies) ||
        contextCompanies.length === 0 ||
        !hasContextCompany)) ||
      fiscalYearsStatus === 404);
  const isContextAuthFailure =
    companiesStatus === 401 ||
    companiesStatus === 403 ||
    fiscalYearsStatus === 401 ||
    (fiscalYearsStatus === 403 && !isStaleCompanySelection);

  React.useEffect(() => {
    const handleStorage = (event: StorageEvent) => {
      if (event.key === null || event.key === ACTIVE_FISCAL_SELECTION_STORAGE_KEY) {
        setStorageSyncTick((tick) => tick + 1);
      }
    };
    const handleSelectionChanged = () => {
      setStorageSyncTick((tick) => tick + 1);
    };
    window.addEventListener("storage", handleStorage);
    window.addEventListener(ACTIVE_FISCAL_SELECTION_CHANGED_EVENT, handleSelectionChanged);
    return () => {
      window.removeEventListener("storage", handleStorage);
      window.removeEventListener(ACTIVE_FISCAL_SELECTION_CHANGED_EVENT, handleSelectionChanged);
    };
  }, []);

  React.useEffect(() => {
    if (!mounted || !isAuthReady) return;

    // Public auth routes (/login, /register, /forgot-password, /reset-password)
    // must never trigger bootstrap redirects or API-driven logout flows. Clear any
    // stale auth state silently once and return.
    if (isAuthPage) {
      if (!authRedirectTriggeredRef.current) {
        authRedirectTriggeredRef.current = true;
        clearActiveFiscalSelection();
        setActiveFiscalSelection(null);
        prevCompanyIdRef.current = null;
        prevFiscalYearIdRef.current = null;
        dispatch(wipeBranchSession());
        dispatch(logoutAction());
        dispatch(api.util.resetApiState());
        clearTokenSnapshot();
        clearAuthCookies();
        if (typeof window !== "undefined") {
          try {
            window.localStorage.removeItem("erpai.cachedUser");
          } catch {
          }
        }
      }
      return;
    }

    // Reset redirect latch once authenticated outside auth pages so future
    // context auth failures are never swallowed.
    if (isAuthenticated) {
      authRedirectTriggeredRef.current = false;
    }

    // When unauthenticated on a non-auth route, reset in-memory selection state
    // and let <ProtectedRoute> redirect straight to /login without bouncing
    // through /companies or wiping persisted localStorage selection prematurely.
    if (!isAuthenticated) {
      setActiveFiscalSelection(null);
      prevCompanyIdRef.current = null;
      prevFiscalYearIdRef.current = null;
      return;
    }

    if (isContextAuthFailure) {
      if (authRedirectTriggeredRef.current) return;
      authRedirectTriggeredRef.current = true;
      clearActiveFiscalSelection();
      dispatch(wipeBranchSession());
      dispatch(logoutAction());
      dispatch(api.util.resetApiState());
      clearTokenSnapshot();
      clearAuthCookies();
      if (typeof window !== "undefined") {
        try {
          window.localStorage.removeItem("erpai.cachedUser");
        } catch {
        }
        window.location.replace("/login");
        return;
      }
      router.replace("/login");
      return;
    }

    const selection = readActiveFiscalSelection();
    const pendingUrlSelection = !isCompanySetupPage ? readPendingUrlCompanySelection() : null;

    if (selection !== null && pendingUrlSelection !== null) {
      stripCompanySelectionParamsFromUrl();
    }

    const staleCompany =
      selection !== null &&
      ((isCompaniesSuccess &&
        !isCompaniesFetching &&
        (!Array.isArray(contextCompanies) ||
          contextCompanies.length === 0 ||
          !contextCompanies.some((c) => Number(c.id) === Number(selection.companyId)))) ||
        fiscalYearsStatus === 404);

    if (staleCompany) {
      if (!isCompanySetupPage && !companyRedirectTriggeredRef.current) {
        companyRedirectTriggeredRef.current = true;
        console.warn("[AppLayout redirect -> /companies]", {
          reason: "staleCompany",
          pathname,
          selection,
          isCompaniesSuccess,
          isCompaniesFetching,
          contextCompanyIds: Array.isArray(contextCompanies)
            ? contextCompanies.map((c) => c.id)
            : contextCompanies,
          fiscalYearsStatus,
        });
      }
      clearActiveFiscalSelection();
      dispatch(wipeBranchSession());
      setActiveFiscalSelection(null);
      if (!isCompanySetupPage) {
        router.replace("/companies");
      }
      return;
    }

    if (!selection && !isCompanySetupPage && pendingUrlSelection !== null) {
      if (!isCompaniesSuccess || isCompaniesFetching) {
        return;
      }
      const matchedCompany = Array.isArray(contextCompanies)
        ? contextCompanies.find((c) => Number(c.id) === pendingUrlSelection.companyId)
        : undefined;
      if (matchedCompany) {
        const recoveredSelection: ActiveFiscalSelection = {
          companyId: matchedCompany.id,
          fiscalYearId: pendingUrlSelection.fiscalYearId,
          companyName: matchedCompany.companyName,
          fiscalYearName: "Active fiscal year",
          businessType: matchedCompany.businessType ?? null,
          enabledModules: matchedCompany.enabledModules,
          vatRegistered: matchedCompany.vatRegistered,
        };
        try {
          window.localStorage.setItem(
            ACTIVE_FISCAL_SELECTION_STORAGE_KEY,
            JSON.stringify(recoveredSelection)
          );
        } catch {
          // Proceed with in-memory selection if storage write fails.
        }
        setActiveFiscalSelection(recoveredSelection);
        stripCompanySelectionParamsFromUrl();
        companyRedirectTriggeredRef.current = false;
        return;
      }
      stripCompanySelectionParamsFromUrl();
    }

    setActiveFiscalSelection(selection);
    if (!selection && !isCompanySetupPage) {
      if (!companyRedirectTriggeredRef.current) {
        companyRedirectTriggeredRef.current = true;
        console.warn("[AppLayout redirect -> /companies]", {
          reason: "missingSelection",
          pathname,
          selection,
          rawStoredSelection:
            typeof window !== "undefined"
              ? window.localStorage.getItem(ACTIVE_FISCAL_SELECTION_STORAGE_KEY)
              : null,
          isAuthenticated,
          isAuthReady,
        });
        router.replace("/companies");
      }
    } else {
      companyRedirectTriggeredRef.current = false;
    }
  }, [
    mounted,
    isAuthReady,
    isAuthenticated,
    isContextAuthFailure,
    isAuthPage,
    isCompanySetupPage,
    isCompaniesSuccess,
    isCompaniesFetching,
    contextCompanies,
    fiscalYearsStatus,
    pathname,
    router,
    dispatch,
    storageSyncTick,
  ]);

  React.useEffect(() => {
    if (!activeFiscalSelection) return;
    const company = contextCompanies.find((item) => item.id === activeFiscalSelection.companyId);
    if (!company || contextFiscalYears.length === 0) return;

    const activeCompanyYear = contextFiscalYears.find((item) => item.active);
    const fiscalYear = activeCompanyYear
      ?? contextFiscalYears.find((item) => item.id === activeFiscalSelection.fiscalYearId)
      ?? contextFiscalYears[0];
    if (!fiscalYear) return;

    const targetModules = company.enabledModules ?? activeFiscalSelection.enabledModules ?? [];
    const currentModules = activeFiscalSelection.enabledModules ?? [];
    const modulesMatch =
      currentModules.length === targetModules.length &&
      currentModules.every((m, idx) => m === targetModules[idx]);

    if (
      fiscalYear.id === activeFiscalSelection.fiscalYearId &&
      company.companyName === activeFiscalSelection.companyName &&
      fiscalYear.name === activeFiscalSelection.fiscalYearName &&
      (activeFiscalSelection.businessType ?? null) === (company.businessType ?? null) &&
      modulesMatch
    ) {
      return;
    }

    const resolvedSelection = {
      ...activeFiscalSelection,
      fiscalYearId: fiscalYear.id,
      companyName: company.companyName,
      fiscalYearName: fiscalYear.name,
      businessType: company.businessType ?? activeFiscalSelection.businessType,
      enabledModules: company.enabledModules ?? activeFiscalSelection.enabledModules,
      vatRegistered: company.vatRegistered ?? activeFiscalSelection.vatRegistered,
    };
    setActiveFiscalSelection(resolvedSelection);
    window.localStorage.setItem(ACTIVE_FISCAL_SELECTION_STORAGE_KEY, JSON.stringify(resolvedSelection));
  }, [activeFiscalSelection, contextCompanies, contextFiscalYears]);

  // RTK Query caches by endpoint + params, not by the X-Company-Id header, so
  // switching companies would otherwise show the previous company's data until
  // a manual refresh. Reset the cache whenever the active company changes.
  const prevCompanyIdRef = React.useRef<number | null>(null);
  React.useEffect(() => {
    const companyId = activeFiscalSelection?.companyId ?? null;
    if (companyId !== null && prevCompanyIdRef.current !== null && prevCompanyIdRef.current !== companyId) {
      dispatch(resetBranchState());
      dispatch(api.util.resetApiState());
    }
    prevCompanyIdRef.current = companyId;
  }, [activeFiscalSelection?.companyId, dispatch]);

  // Switching fiscal years must not keep the previous fiscal year's cached
  // branch-scoped data. Reset in-memory state and cache; branch list is refetched below.
  const prevFiscalYearIdRef = React.useRef<number | null>(null);
  React.useEffect(() => {
    const fiscalYearId = activeFiscalSelection?.fiscalYearId ?? null;
    if (fiscalYearId !== null && prevFiscalYearIdRef.current !== null && prevFiscalYearIdRef.current !== fiscalYearId) {
      dispatch(resetBranchState());
      dispatch(api.util.resetApiState());
    }
    prevFiscalYearIdRef.current = fiscalYearId;
  }, [activeFiscalSelection?.fiscalYearId, dispatch]);

  React.useEffect(() => {
    if (!shouldResolveFiscalYears || !activeFiscalSelection?.companyId) return;
    const companyId = activeFiscalSelection.companyId;
    // Do not re-fetch when branches are already loaded for this company —
    // prevents an infinite refetch loop on every render.
    if (branchLoaded && branchCompanyId != null && String(branchCompanyId) === String(companyId)) {
      return;
    }
    dispatch(restoreBranchSelection(companyId));
    void dispatch(fetchMyBranches(companyId));
  // `branchLoaded` and `branchCompanyId` are read inside the guard but
  // intentionally not in the dependency array: including them would cause
  // `fetchMyBranches` to re-dispatch when `pending` sets `activeCompanyId`
  // before `fulfilled` sets `loaded = true`. The guard prevents stale fetches.
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [shouldResolveFiscalYears, activeFiscalSelection?.companyId, activeFiscalSelection?.fiscalYearId, dispatch]);

  const availableBranches = useAppSelector((state) => state.branch.availableBranches);
  const branchLoaded = useAppSelector((state) => state.branch.loaded);
  const branchError = useAppSelector((state) => state.branch.error);
  const branchCompanyId = useAppSelector((state) => state.branch.activeCompanyId ?? null);
  const isAdmin = useIsAdmin();

  React.useEffect(() => {
    if (!shouldResolveFiscalYears || !branchLoaded) return;

    // A failed branch lookup must never reuse a stale persisted selection.
    if (branchError) {
      dispatch(clearBranchSelection());
      return;
    }

    // No assigned branches means no valid branch can be selected, but the
    // fetch itself succeeded — keep loaded = true so the shell renders.
    if (availableBranches.length === 0) {
      return;
    }

    const activeBranchId = (store.getState() as { branch: { activeBranchId: number | null } }).branch.activeBranchId;
    if (activeBranchId !== null && !availableBranches.some((branch) => branch.id === activeBranchId)) {
      dispatch(clearBranchSelection());
    }
  }, [shouldResolveFiscalYears, branchLoaded, branchError, availableBranches, dispatch]);

  if (noShell || isAuthPage) {
    return <>{children}</>;
  }

  if (isCompanySetupPage) {
    return (
      <div className="min-h-screen bg-background">
        <header className="flex min-h-14 items-center justify-between gap-2 border-b border-[#29445f] bg-[#102a43] px-3 text-white sm:h-16 sm:px-8">
          <Link href="/companies" className="flex min-w-0 items-center gap-2 font-semibold">
            <span className="flex size-8 shrink-0 items-center justify-center rounded-lg bg-primary text-sm font-bold text-primary-foreground">E</span>
            {siteConfig.shortName}
          </Link>
          <div className="flex shrink-0 items-center gap-1 sm:gap-2">
            <ThemeToggle />
            <UserMenu />
          </div>
        </header>
        {children}
      </div>
    );
  }

  if (!isAuthenticated) {
    return <>{children}</>;
  }

  if (isContextAuthFailure) {
    return (
      <div className="min-h-screen bg-background flex items-center justify-center">
        <div className="flex flex-col items-center gap-4 p-8">
          <div className="animate-spin rounded-full h-10 w-10 border-3 border-primary border-t-transparent" />
          <p className="text-sm text-muted-foreground">Redirecting to sign in…</p>
        </div>
      </div>
    );
  }

  const isBootstrapping = isAuthenticated && (!mounted || !isAuthReady);
  if (isBootstrapping) {
    return (
      <div className="min-h-screen bg-background flex items-center justify-center">
        <div className="flex flex-col items-center gap-4 p-8">
          <div className="animate-spin rounded-full h-10 w-10 border-3 border-primary border-t-transparent" />
          <p className="text-sm text-muted-foreground">Loading company context…</p>

        </div>
      </div>
    );
  }

  if (!activeFiscalSelection && !isCompanySetupPage) {
    if (mounted && readPendingUrlCompanySelection() !== null) {
      return (
        <div className="min-h-screen bg-background flex items-center justify-center">
          <div className="flex flex-col items-center gap-4 p-8">
            <div className="animate-spin rounded-full h-10 w-10 border-3 border-primary border-t-transparent" />
            <p className="text-sm text-muted-foreground">Loading company context…</p>
          </div>
        </div>
      );
    }
    return null;
  }

  if (branchError) {
    return (
      <div className="min-h-screen bg-background flex items-center justify-center">
        <div className="flex flex-col items-center gap-4 p-8">
          <div className="rounded-lg border border-destructive/20 bg-destructive/10 p-4">
            <p className="text-sm text-destructive font-medium">Failed to load branch context</p>
            <p className="text-xs text-muted-foreground mt-1">
              {branchError}
            </p>
            <Button
              onClick={() => {
                dispatch(resetBranchState());
                const companyId = activeFiscalSelection?.companyId ?? 0;
                if (companyId > 0 && (!branchLoaded || String(branchCompanyId) !== String(companyId))) {
                  void dispatch(fetchMyBranches(companyId));
                }
              }}
            >
              Retry
            </Button>
          </div>
        </div>
      </div>
    );
  }

  if (!branchLoaded) {
    return (
      <div className="min-h-screen bg-background flex items-center justify-center">
        <div className="flex flex-col items-center gap-4 p-8">
          <div className="animate-spin rounded-full h-10 w-10 border-3 border-primary border-t-transparent" />
          <p className="text-sm text-muted-foreground">Loading company context…</p>

        </div>
      </div>
    );
  }

  // At this point, activeFiscalSelection is guaranteed to be non-null for the main app shell
  const activeSelection = activeFiscalSelection!;

  const resolvedFiscalYearRecord = contextFiscalYears.find(
    (item) => item.id === activeSelection.fiscalYearId
  );
  const companyContextValue = {
    id: activeSelection.companyId,
    name: activeSelection.companyName,
    businessType: activeSelection.businessType,
    vatRegistered:
      contextCompanies.find((c) => c.id === activeSelection.companyId)?.vatRegistered ??
      activeSelection.vatRegistered ??
      null,
  };
  const fiscalYearContextValue = {
    id: activeSelection.fiscalYearId,
    name: activeSelection.fiscalYearName,
    locked: resolvedFiscalYearRecord?.locked ?? false,
    active: resolvedFiscalYearRecord?.active ?? true,
  };

  if (isPosKiosk && isPosPage) {
    return (
      <CompanyProvider
        company={companyContextValue}
        fiscalYear={fiscalYearContextValue}
      >
        <div key={pathname} className="flex h-screen w-screen flex-col overflow-hidden bg-slate-950">
          {children}
        </div>
      </CompanyProvider>
    );
  }

  return (
    <SidebarProvider defaultOpen={!isPosPage}>
      <AppSidebar selection={activeSelection} />
      <main
        data-slot="sidebar-inset"
        className={cn(
          "relative flex w-full min-w-0 flex-1 flex-col bg-background",
          "md:peer-data-[variant=inset]:m-2 md:peer-data-[variant=inset]:ml-0 md:peer-data-[variant=inset]:rounded-xl md:peer-data-[variant=inset]:shadow-sm md:peer-data-[variant=inset]:peer-data-[state=collapsed]:ml-2",
          className
        )}
      >
        <SiteHeaderWithControls
          breadcrumbs={breadcrumbs}
          selection={activeSelection}
          fiscalYearLocked={fiscalYearContextValue.locked}
          canSwitchCompany={
            isAdmin || (contextCompanies ?? []).length > 1
          }
        />
        {!isPosPage && (
          <div className="flex flex-col gap-3 border-b border-border bg-card px-4 py-4 sm:flex-row sm:items-center sm:justify-between sm:px-6 lg:px-8">
            <div className="min-w-0">
              <p className="truncate text-lg font-semibold tracking-tight text-foreground sm:text-xl">{activeSelection.companyName}</p>
              <p className="mt-1 flex flex-wrap items-center gap-2 text-sm text-muted-foreground">
                <span>
                  Current fiscal year:{" "}
                  <span className="font-medium text-primary">{activeSelection.fiscalYearName}</span>
                </span>
                {fiscalYearContextValue.locked && (
                  <span className="inline-flex items-center gap-1 rounded-full border border-amber-300 bg-amber-100 px-2 py-0.5 text-xs font-medium text-amber-800 dark:border-amber-700/60 dark:bg-amber-950/60 dark:text-amber-200">
                    <Lock className="size-3" />
                    Locked (read-only)
                  </span>
                )}
              </p>
            </div>
            <Link
              href={`/companies/${activeSelection.companyId}/fiscal-years`}
              className="inline-flex h-11 w-full shrink-0 items-center justify-center rounded-lg border border-border bg-background px-4 text-sm font-medium text-foreground transition-colors hover:bg-accent hover:text-accent-foreground sm:h-9 sm:w-auto"
            >
              Switch fiscal year
            </Link>
          </div>
        )}
        <div className="flex flex-1 flex-col">
          {!isPosPage && breadcrumbs && breadcrumbs.length > 0 && (
            <div className="px-4 py-3 sm:px-6 lg:px-8">
              <Breadcrumb items={breadcrumbs} />
            </div>
          )}
          {!isPosPage && <Separator />}
          <div className="flex flex-1 flex-col">
            <CompanyProvider
              company={companyContextValue}
              fiscalYear={fiscalYearContextValue}
            >
              {/*
                Keyed on the path so this wrapper is remounted together with the
                page it holds, which is what replays the entrance animation on
                every navigation. Without the key the element is reused and the
                animation only ever runs once, on first load.

                Only the page subtree is inside the key - the sidebar, the header
                and the fiscal-year context above it are deliberately outside, so
                a navigation never disturbs them. RTK Query survives the remount
                on its cache (`refetchOnMountOrArgChange: false`), so this costs
                no extra requests.

                `motion-safe:` skips the animation entirely for anyone who has
                asked their OS for reduced motion.
              */}
              <div
                key={pathname}
                className="flex flex-1 flex-col motion-safe:animate-nav-fade-in"
              >
                {children}
              </div>
            </CompanyProvider>
          </div>
        </div>
        {!isPosPage && <SiteFooter />}
      </main>
    </SidebarProvider>
  );
}

function SiteHeaderWithControls({
  breadcrumbs,
  selection,
  fiscalYearLocked = false,
  canSwitchCompany = true,
}: {
  breadcrumbs?: { label: string; href?: string }[];
  selection: ActiveFiscalSelection;
  fiscalYearLocked?: boolean;
  canSwitchCompany?: boolean;
}) {
  const { setOpenMobile } = useSidebar();

  return (
    <header className="sticky top-0 z-40 flex h-14 items-center justify-between gap-2 border-b border-[#29445f] bg-[#102a43] px-3 text-white shadow-sm sm:h-16 sm:px-6 lg:px-8">
      <div className="flex min-w-0 flex-1 items-center gap-2">
        <Button
          type="button"
          variant="ghost"
          size="icon"
          onClick={() => setOpenMobile(true)}
          aria-label="Open navigation menu"
          data-sidebar="mobile-trigger"
          className="size-9 shrink-0 border border-white/15 bg-white/10 text-white hover:bg-white/20 hover:text-white md:hidden"
        >
          <Menu className="size-5" />
        </Button>

        <Link
          href="/"
          className="flex min-w-0 items-center gap-1.5 font-semibold text-white md:hidden"
        >
          <span className="truncate text-sm">
            {breadcrumbs?.[breadcrumbs.length - 1]?.label || siteConfig.shortName}
          </span>
        </Link>

        <SidebarTrigger className="hidden size-9 shrink-0 text-white hover:bg-white/10 hover:text-white md:inline-flex" />
        <div className="hidden min-w-0 items-center gap-2 truncate text-sm text-slate-200 md:flex">
          <span className="max-w-48 truncate font-medium">{selection.companyName}</span>
          <span className="text-slate-400">/</span>
          <span className="max-w-40 truncate">{selection.fiscalYearName}</span>
          {fiscalYearLocked && (
            <span className="inline-flex items-center gap-1 rounded-full bg-amber-500/20 px-2 py-0.5 text-xs font-medium text-amber-200">
              <Lock className="size-3" />
              Locked
            </span>
          )}
          <span className="text-slate-400">/</span>
          <span className="max-w-40 truncate text-white">{breadcrumbs?.[breadcrumbs.length - 1]?.label || "Dashboard"}</span>
        </div>
      </div>

      <div className="flex shrink-0 items-center gap-1 sm:gap-2">
        {canSwitchCompany !== false && (
          <Link
            href="/companies"
            title="Switch company"
            className="inline-flex size-9 shrink-0 items-center justify-center rounded-lg text-slate-200 transition-colors hover:bg-white/10 hover:text-white sm:w-auto sm:gap-2 sm:px-3"
          >
            <Building2 className="size-4" />
            <span className="hidden text-sm font-medium sm:inline">Switch company</span>
          </Link>
        )}
        <BranchSwitcher />
        <NotificationArea className="size-9 shrink-0 text-white hover:bg-white/10 hover:text-white" />
        <ThemeToggle />
        <UserMenu />
      </div>
    </header>
  );
}
