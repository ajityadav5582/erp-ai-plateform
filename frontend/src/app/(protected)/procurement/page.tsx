"use client";

import { useEffect, useMemo, useState } from "react";
import Link from "next/link";
import {
  AlertTriangle,
  ArrowRight,
  ArrowUpRight,
  BarChart3,
  Building2,
  CheckCircle2,
  CreditCard,
  FileCheck,
  Inbox,
  Layers,
  ListChecks,
  Lock,
  Plus,
  RefreshCw,
  RotateCcw,
  Settings,
  ShieldAlert,
  ShieldCheck,
  ShoppingCart,
  Truck,
} from "lucide-react";

import { useAppSelector } from "@/store/hooks";
import { useSelectedCompany, useSelectedFiscalYear } from "@/config/company-context";
import { useGetCompanyFiscalYearsQuery } from "@/services/company.service";
import {
  useHasAnyPermission,
  useHasPermission,
} from "@/hooks/use-permission";
import { PermissionGate } from "@/components/auth/permission-gate";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ReportErrorBanner,
} from "@/components/common/branch-scope-status";
import { ScopeTabs, type ScopeTab } from "@/components/common/scope-tabs";
import {
  ProcurementAnalyticsFilters,
  type ProcurementPeriodPreset,
} from "@/components/procurement/analytics/procurement-analytics-filters";
import { ProcurementTrendKpiGrid } from "@/components/procurement/analytics/procurement-trend-kpi-grid";
import { SpendFlowTrendChart } from "@/components/procurement/analytics/spend-flow-trend-chart";
import { LifecycleFunnelCard } from "@/components/procurement/analytics/lifecycle-funnel-card";
import { ProcurementExceptionsPanel } from "@/components/procurement/analytics/procurement-exceptions-panel";
import { SupplierScorecardCard } from "@/components/procurement/analytics/supplier-scorecard-card";
import { ItemWarehouseSpendCard } from "@/components/procurement/analytics/item-warehouse-spend-card";
import { ApAgingTaxMixCard } from "@/components/procurement/analytics/ap-aging-tax-mix-card";
import { ThreeWayVarianceCard } from "@/components/procurement/analytics/three-way-variance-card";
import { ForecastBurnRateCard } from "@/components/procurement/analytics/forecast-burn-rate-card";
import { AnomalyDriftInsightsCard } from "@/components/procurement/analytics/anomaly-drift-insights-card";
import {
  useGetProcurementBreakdownsQuery,
  useGetProcurementExceptionsQuery,
  useGetProcurementIntelligenceQuery,
  useGetProcurementTrendsQuery,
  type AnalyticsGranularity,
} from "@/services/procurement-analytics.service";
import {
  useGetProcurementOverviewSummaryQuery,
  type ProcurementCurrencyAmount,
} from "@/services/procurement-overview.service";
import { useGetApprovalInboxQuery } from "@/services/purchase-requisition.service";
import { useGetPurchaseOrdersQuery } from "@/services/purchase-order.service";
import { useGetGoodsReceiptsQuery } from "@/services/goods-receipt.service";
import { useGetOutstandingInvoicesQuery } from "@/services/purchase-invoice.service";
import { useGetPurchaseReturnsQuery } from "@/services/purchase-return.service";
import { useGetSuppliersQuery } from "@/services/supplier.service";
import { useGetWorkflowConfigurationQuery } from "@/services/workflow-configuration.service";

import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { Skeleton } from "@/components/ui/skeleton";
import { Badge } from "@/components/ui/badge";
import { RequisitionStatusBadge } from "@/components/requisitions/requisition-status-badge";
import {
  PurchaseInvoiceStatusBadge,
  PurchaseOrderStatusBadge,
  PurchaseReturnStatusBadge,
} from "@/components/procurement/procurement-status-badge";
import {
  formatCurrencyTotals,
  formatMoney,
  isOverdue,
} from "@/lib/procurement-format";
import { bsToAd, safeAdToBs, todayISO } from "@/lib/nepali-date";
import { cn } from "@/lib/utils";

type DashboardMode = "analytics" | "queues";
type ActionTab = "approvals" | "orders" | "invoices" | "receipts" | "returns";

const COMPANY_WIDE_ROLES = new Set(["SUPER_ADMIN", "TENANT_ADMIN", "OWNER"]);

const MODE_TABS: ScopeTab[] = [
  {
    value: "analytics",
    label: "Analytics & Trends",
    icon: BarChart3,
    hint: "Spend velocity, lifecycle conversion, and risk exceptions",
  },
  {
    value: "queues",
    label: "Live Work Queues",
    icon: ListChecks,
    hint: "Active approvals, open POs, receipts, bills, and debit notes",
  },
];

function formatBucketTotals(
  entries: ProcurementCurrencyAmount[] | undefined,
  emptyFallback = "No balance"
): string {
  if (!entries || entries.length === 0) return emptyFallback;
  return formatCurrencyTotals(entries);
}

function addDaysISO(adISO: string, deltaDays: number): string {
  const date = new Date(`${adISO}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + deltaDays);
  return date.toISOString().slice(0, 10);
}

function computePresetRange(
  preset: Exclude<ProcurementPeriodPreset, "custom">,
  activeFy?: { startDateAd: string | null; endDateAd: string | null } | null
): { from: string; to: string; granularity: AnalyticsGranularity } {
  const to = todayISO();
  const bsToday = safeAdToBs(to);

  if (preset === "last-30") {
    return {
      from: addDaysISO(to, -29),
      to,
      granularity: "WEEK",
    };
  }

  if (preset === "bs-month") {
    if (bsToday) {
      return {
        from: bsToAd(bsToday.year, bsToday.month, 1),
        to,
        granularity: "WEEK",
      };
    }
    return {
      from: `${to.slice(0, 8)}01`,
      to,
      granularity: "WEEK",
    };
  }

  if (preset === "fy") {
    if (activeFy?.startDateAd) {
      const boundedTo =
        activeFy.endDateAd && to > activeFy.endDateAd ? activeFy.endDateAd : to;
      return {
        from: activeFy.startDateAd,
        to: boundedTo,
        granularity: bsToday ? "BS_MONTH" : "AD_MONTH",
      };
    }
    if (bsToday) {
      const fyStartYear = bsToday.month >= 4 ? bsToday.year : bsToday.year - 1;
      return {
        from: bsToAd(fyStartYear, 4, 1),
        to,
        granularity: "BS_MONTH",
      };
    }
    return {
      from: `${to.slice(0, 8)}01`,
      to,
      granularity: "AD_MONTH",
    };
  }

  // Default: last 6 BS months (or 6 AD months if outside BS table)
  if (bsToday) {
    let startYear = bsToday.year;
    let startMonth = bsToday.month - 5;
    while (startMonth <= 0) {
      startMonth += 12;
      startYear -= 1;
    }
    try {
      return {
        from: bsToAd(startYear, startMonth, 1),
        to,
        granularity: "BS_MONTH",
      };
    } catch {
      // Fallback below
    }
  }
  const past = new Date(`${to}T00:00:00Z`);
  past.setUTCMonth(past.getUTCMonth() - 5);
  past.setUTCDate(1);
  return {
    from: past.toISOString().slice(0, 10),
    to,
    granularity: "AD_MONTH",
  };
}

export default function ProcurementDashboardPage() {
  const selectedCompany = useSelectedCompany();
  const selectedFiscalYear = useSelectedFiscalYear();
  const { data: fiscalYears = [] } = useGetCompanyFiscalYearsQuery(selectedCompany?.id ?? 0, {
    skip: !selectedCompany?.id,
  });
  const activeFiscalYear = useMemo(
    () =>
      fiscalYears.find((fy) => fy.id === selectedFiscalYear?.id) ??
      fiscalYears.find((fy) => fy.active) ??
      fiscalYears[0] ??
      null,
    [fiscalYears, selectedFiscalYear?.id]
  );
  const { activeBranchId, activeBranchName, availableBranches } = useAppSelector(
    (state) => state.branch
  );
  const roles = useAppSelector((state) => state.auth.user?.roles ?? []);
  const canViewCompanyWide = useMemo(
    () => roles.some((role) => COMPANY_WIDE_ROLES.has(role)),
    [roles]
  );

  // Domain permissions so partial roles never fire unauthorized requests.
  const canViewReqs = useHasAnyPermission([
    "PR_VIEW",
    "PR_APPROVE",
    "PR_REJECT",
  ]);
  const canDecideInbox = useHasAnyPermission(["PR_APPROVE", "PR_REJECT"]);
  const canViewOrders = useHasPermission("PURCHASE_ORDER_VIEW");
  const canViewReceipts = useHasPermission("GOODS_RECEIPT_VIEW");
  const canViewInvoices = useHasPermission("PURCHASE_INVOICE_VIEW");
  const canViewReturns = useHasAnyPermission([
    "PURCHASE_RETURN_VIEW",
    "PURCHASE_INVOICE_VIEW",
  ]);
  const canViewPayments = useHasPermission("SUPPLIER_PAYMENT_VIEW");
  const canViewSuppliers = useHasPermission("VENDOR_VIEW");
  const canViewWorkflow = useHasPermission("PR_VIEW");

  const hasAnyProcurementRead =
    canViewReqs ||
    canViewOrders ||
    canViewReceipts ||
    canViewInvoices ||
    canViewReturns ||
    canViewPayments;

  const branchReady = activeBranchId != null || canViewCompanyWide;

  // Mode + Analytics Filters State
  const [mode, setMode] = useState<DashboardMode>("analytics");
  const initialRange = useMemo(() => computePresetRange("last-6-months"), []);
  const [preset, setPreset] = useState<ProcurementPeriodPreset>("last-6-months");
  const [fromDate, setFromDate] = useState<string>(initialRange.from);
  const [toDate, setToDate] = useState<string>(initialRange.to);
  const [granularity, setGranularity] = useState<AnalyticsGranularity>(
    initialRange.granularity
  );
  const [companyWideScope, setCompanyWideScope] = useState<boolean>(false);
  const [selectedCurrency, setSelectedCurrency] = useState<string | undefined>(
    undefined
  );

  useEffect(() => {
    if (!canViewCompanyWide && companyWideScope) {
      setCompanyWideScope(false);
    } else if (canViewCompanyWide && activeBranchId == null) {
      setCompanyWideScope(true);
    }
  }, [canViewCompanyWide, companyWideScope, activeBranchId]);

  const effectiveCompanyWide = canViewCompanyWide && companyWideScope;

  const handlePresetSelect = (
    nextPreset: Exclude<ProcurementPeriodPreset, "custom">
  ) => {
    const range = computePresetRange(nextPreset, activeFiscalYear);
    setPreset(nextPreset);
    setFromDate(range.from);
    setToDate(range.to);
    setGranularity(range.granularity);
  };

  // Phase 1 Analytics Queries
  const {
    data: trendData,
    isLoading: trendsLoading,
    isFetching: trendsFetching,
    isError: trendsError,
    error: trendsErrorObj,
    refetch: refetchTrends,
  } = useGetProcurementTrendsQuery(
    {
      from: fromDate,
      to: toDate,
      granularity,
      branchId: effectiveCompanyWide ? null : activeBranchId,
      companyWide: effectiveCompanyWide,
      currency: selectedCurrency,
    },
    {
      skip:
        mode !== "analytics" ||
        !branchReady ||
        !hasAnyProcurementRead ||
        !fromDate ||
        !toDate ||
        fromDate > toDate,
    }
  );

  const {
    data: exceptionsData,
    isLoading: exceptionsLoading,
    isFetching: exceptionsFetching,
    isError: exceptionsError,
    error: exceptionsErrorObj,
    refetch: refetchExceptions,
  } = useGetProcurementExceptionsQuery(
    {
      branchId: effectiveCompanyWide ? null : activeBranchId,
      companyWide: effectiveCompanyWide,
      limit: 10,
    },
    {
      skip: mode !== "analytics" || !branchReady || !hasAnyProcurementRead,
    }
  );

  const {
    data: breakdownsData,
    isLoading: breakdownsLoading,
    isFetching: breakdownsFetching,
    isError: breakdownsError,
    error: breakdownsErrorObj,
    refetch: refetchBreakdowns,
  } = useGetProcurementBreakdownsQuery(
    {
      from: fromDate,
      to: toDate,
      branchId: effectiveCompanyWide ? null : activeBranchId,
      companyWide: effectiveCompanyWide,
      currency: selectedCurrency,
      limit: 8,
    },
    {
      skip:
        mode !== "analytics" ||
        !branchReady ||
        !hasAnyProcurementRead ||
        !fromDate ||
        !toDate ||
        fromDate > toDate,
    }
  );

  const {
    data: intelligenceData,
    isLoading: intelligenceLoading,
    isFetching: intelligenceFetching,
    isError: intelligenceError,
    error: intelligenceErrorObj,
    refetch: refetchIntelligence,
  } = useGetProcurementIntelligenceQuery(
    {
      from: fromDate,
      to: toDate,
      branchId: effectiveCompanyWide ? null : activeBranchId,
      companyWide: effectiveCompanyWide,
      currency: selectedCurrency,
      limit: 10,
    },
    {
      skip:
        mode !== "analytics" ||
        !branchReady ||
        !hasAnyProcurementRead ||
        !fromDate ||
        !toDate ||
        fromDate > toDate,
    }
  );

  // Live Work Queues Mode State & Queries
  const availableTabs = useMemo<ActionTab[]>(() => {
    const tabs: ActionTab[] = [];
    if (canDecideInbox) tabs.push("approvals");
    if (canViewOrders) tabs.push("orders");
    if (canViewInvoices) tabs.push("invoices");
    if (canViewReceipts) tabs.push("receipts");
    if (canViewReturns) tabs.push("returns");
    return tabs;
  }, [
    canDecideInbox,
    canViewOrders,
    canViewInvoices,
    canViewReceipts,
    canViewReturns,
  ]);

  const [activeTab, setActiveTab] = useState<ActionTab>("orders");

  useEffect(() => {
    if (availableTabs.length > 0 && !availableTabs.includes(activeTab)) {
      setActiveTab(availableTabs[0]!);
    }
  }, [availableTabs, activeTab]);

  const {
    data: summary,
    isLoading: summaryLoading,
    isFetching: summaryFetching,
    isError: summaryError,
    error: summaryErrorObj,
    refetch: refetchSummary,
  } = useGetProcurementOverviewSummaryQuery(
    activeBranchId != null ? { branchId: activeBranchId } : undefined,
    { skip: mode !== "queues" || !branchReady || !hasAnyProcurementRead }
  );

  const {
    data: suppliersData,
    isLoading: suppliersLoading,
    isFetching: suppliersFetching,
    refetch: refetchSuppliers,
  } = useGetSuppliersQuery(
    { page: 0, size: 1, sort: "name,asc" },
    { skip: mode !== "queues" || !branchReady || !canViewSuppliers }
  );

  const { data: workflowConfig, refetch: refetchWorkflow } =
    useGetWorkflowConfigurationQuery(undefined, {
      skip: !branchReady || !canViewWorkflow,
    });

  const {
    data: inboxData,
    isLoading: inboxLoading,
    isFetching: inboxFetching,
    isError: inboxError,
    error: inboxErrorObj,
    refetch: refetchInbox,
  } = useGetApprovalInboxQuery(
    { page: 0, size: 8 },
    {
      skip:
        mode !== "queues" ||
        !branchReady ||
        !canDecideInbox ||
        activeTab !== "approvals",
    }
  );

  const {
    data: ordersData,
    isLoading: ordersLoading,
    isFetching: ordersFetching,
    isError: ordersError,
    error: ordersErrorObj,
    refetch: refetchOrders,
  } = useGetPurchaseOrdersQuery(
    { page: 0, size: 8, sort: "orderDate,desc" },
    {
      skip:
        mode !== "queues" ||
        !branchReady ||
        !canViewOrders ||
        activeTab !== "orders",
    }
  );

  const {
    data: outstandingInvoicesData,
    isLoading: outstandingLoading,
    isFetching: outstandingFetching,
    isError: invoicesError,
    error: invoicesErrorObj,
    refetch: refetchOutstanding,
  } = useGetOutstandingInvoicesQuery(
    { page: 0, size: 8 },
    {
      skip:
        mode !== "queues" ||
        !branchReady ||
        !canViewInvoices ||
        activeTab !== "invoices",
    }
  );

  const {
    data: receiptsData,
    isLoading: receiptsLoading,
    isFetching: receiptsFetching,
    isError: receiptsError,
    error: receiptsErrorObj,
    refetch: refetchReceipts,
  } = useGetGoodsReceiptsQuery(
    { page: 0, size: 8, sort: "receiptDate,desc" },
    {
      skip:
        mode !== "queues" ||
        !branchReady ||
        !canViewReceipts ||
        activeTab !== "receipts",
    }
  );

  const {
    data: returnsData,
    isLoading: returnsLoading,
    isFetching: returnsFetching,
    isError: returnsError,
    error: returnsErrorObj,
    refetch: refetchReturns,
  } = useGetPurchaseReturnsQuery(
    { page: 0, size: 8, sort: "returnDate,desc" },
    {
      skip:
        mode !== "queues" ||
        !branchReady ||
        !canViewReturns ||
        activeTab !== "returns",
    }
  );

  const isRefreshing =
    trendsFetching ||
    exceptionsFetching ||
    breakdownsFetching ||
    intelligenceFetching ||
    summaryFetching ||
    suppliersFetching ||
    inboxFetching ||
    ordersFetching ||
    receiptsFetching ||
    outstandingFetching ||
    returnsFetching;

  const handleRefreshAll = () => {
    if (!branchReady) return;
    if (canViewWorkflow) void refetchWorkflow();

    if (mode === "analytics") {
      if (hasAnyProcurementRead) {
        void refetchTrends();
        void refetchExceptions();
        void refetchBreakdowns();
        void refetchIntelligence();
      }
      return;
    }

    if (hasAnyProcurementRead) void refetchSummary();
    if (canViewSuppliers) void refetchSuppliers();
    if (canDecideInbox && activeTab === "approvals") void refetchInbox();
    if (canViewOrders && activeTab === "orders") void refetchOrders();
    if (canViewInvoices && activeTab === "invoices") void refetchOutstanding();
    if (canViewReceipts && activeTab === "receipts") void refetchReceipts();
    if (canViewReturns && activeTab === "returns") void refetchReturns();
  };

  const approvalRequired =
    workflowConfig?.purchaseRequisitionApprovalRequired ?? true;

  const reqSummary = summary?.requisitions;
  const poSummary = summary?.purchaseOrders;
  const grnSummary = summary?.goodsReceipts;
  const invSummary = summary?.purchaseInvoices;
  const retSummary = summary?.purchaseReturns;
  const paySummary = summary?.supplierPayments;

  const failedStockPostsCount =
    (grnSummary?.authorized ? grnSummary.failedOrPendingStockPostCount : 0) +
    (retSummary?.authorized ? retSummary.failedOrPendingStockPostCount : 0);
  const overdueDeliveriesCount = poSummary?.authorized
    ? poSummary.overdueDeliveryCount
    : 0;
  const overdueInvoicesCount = invSummary?.authorized
    ? invSummary.overdueCount
    : 0;
  const hasOperationalAlerts =
    failedStockPostsCount > 0 ||
    overdueDeliveriesCount > 0 ||
    overdueInvoicesCount > 0;

  const activeTabError = useMemo(() => {
    if (activeTab === "approvals" && inboxError) {
      return { error: inboxErrorObj, retry: refetchInbox };
    }
    if (activeTab === "orders" && ordersError) {
      return { error: ordersErrorObj, retry: refetchOrders };
    }
    if (activeTab === "invoices" && invoicesError) {
      return { error: invoicesErrorObj, retry: refetchOutstanding };
    }
    if (activeTab === "receipts" && receiptsError) {
      return { error: receiptsErrorObj, retry: refetchReceipts };
    }
    if (activeTab === "returns" && returnsError) {
      return { error: returnsErrorObj, retry: refetchReturns };
    }
    return null;
  }, [
    activeTab,
    inboxError,
    inboxErrorObj,
    refetchInbox,
    ordersError,
    ordersErrorObj,
    refetchOrders,
    invoicesError,
    invoicesErrorObj,
    refetchOutstanding,
    receiptsError,
    receiptsErrorObj,
    refetchReceipts,
    returnsError,
    returnsErrorObj,
    refetchReturns,
  ]);

  const invalidDateOrder = Boolean(fromDate && toDate && fromDate > toDate);

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      {/* Header */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-bold tracking-tight text-foreground sm:text-3xl">
              Procurement Overview
            </h1>
            <BranchScopeBadge
              activeBranchId={
                effectiveCompanyWide ? null : activeBranchId
              }
              activeBranchName={
                effectiveCompanyWide ? null : activeBranchName
              }
              fallbackLabel={
                canViewCompanyWide
                  ? "Company-Wide (All Branches)"
                  : "Select Branch"
              }
            />
            {canViewWorkflow && (
              <Badge
                variant="outline"
                className={cn(
                  "hidden items-center gap-1.5 py-0.5 text-xs font-medium sm:inline-flex",
                  approvalRequired
                    ? "border-emerald-500/30 bg-emerald-500/10 text-emerald-700 dark:text-emerald-400"
                    : "border-sky-500/30 bg-sky-500/10 text-sky-700 dark:text-sky-400"
                )}
              >
                {approvalRequired ? (
                  <>
                    <ShieldCheck className="size-3 text-emerald-600 dark:text-emerald-400" />
                    <span>Approval Required</span>
                  </>
                ) : (
                  <>
                    <ShieldAlert className="size-3 text-sky-600 dark:text-sky-400" />
                    <span>Auto-Approval Active</span>
                  </>
                )}
              </Badge>
            )}
          </div>
          <p className="mt-1 text-xs text-muted-foreground sm:text-sm">
            Spend analytics, procure-to-pay trends, SLA metrics, and operational
            queues.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2 sm:self-center">
          <Button
            variant="outline"
            size="sm"
            onClick={handleRefreshAll}
            disabled={isRefreshing || !branchReady}
            className="h-9 gap-1.5 shadow-none"
          >
            <RefreshCw
              className={cn("size-3.5", isRefreshing && "animate-spin")}
            />
            <span className="hidden sm:inline">Refresh Data</span>
          </Button>

          <PermissionGate permission="PURCHASE_ORDER_CREATE">
            <Button
              asChild
              size="sm"
              variant="secondary"
              className="h-9 gap-1.5 shadow-sm"
            >
              <Link href="/purchase-orders?action=new-direct">
                <ShoppingCart className="size-4" />
                <span>Direct PO</span>
              </Link>
            </Button>
          </PermissionGate>

          <PermissionGate
            anyOf={["PURCHASE_RETURN_VIEW", "PURCHASE_INVOICE_VIEW"]}
          >
            <Button
              asChild
              size="sm"
              variant="outline"
              className="h-9 gap-1.5 text-destructive shadow-sm hover:text-destructive"
            >
              <Link href="/purchase-returns">
                <RotateCcw className="size-4" />
                <span>Returns & Debit Notes</span>
              </Link>
            </Button>
          </PermissionGate>

          <PermissionGate permission="PR_CREATE">
            <Button asChild size="sm" className="h-9 gap-1.5 shadow-sm">
              <Link href="/purchase-requisitions">
                <Plus className="size-4" />
                <span>New Requisition</span>
              </Link>
            </Button>
          </PermissionGate>
        </div>
      </div>

      {/* Mode Switcher */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <ScopeTabs
          tabs={MODE_TABS}
          value={mode}
          onValueChange={(next) => setMode(next as DashboardMode)}
          ariaLabel="Procurement dashboard view"
        />

        <PermissionGate permission="PR_ADMIN">
          <Link
            href="/workflow-configuration"
            className="inline-flex items-center gap-1.5 text-xs font-medium text-primary hover:underline"
          >
            <Settings className="size-3.5" />
            <span>Workflow Settings</span>
          </Link>
        </PermissionGate>
      </div>

      {!branchReady && (
        <BranchRequiredBanner description="Select an active branch from the header switcher to load branch-scoped procurement analytics and work queues." />
      )}

      {/* ===================================================================== */}
      {/* MODE 1: PHASE 1 ANALYTICAL & CURRENT TREND DASHBOARD                  */}
      {/* ===================================================================== */}
      {mode === "analytics" && (
        <div className="space-y-6">
          <ProcurementAnalyticsFilters
            preset={preset}
            onPresetSelect={handlePresetSelect}
            from={fromDate}
            to={toDate}
            onFromChange={(val) => {
              setPreset("custom");
              setFromDate(val);
            }}
            onToChange={(val) => {
              setPreset("custom");
              setToDate(val);
            }}
            granularity={granularity}
            onGranularityChange={setGranularity}
            canViewCompanyWide={canViewCompanyWide}
            companyWide={effectiveCompanyWide}
            onCompanyWideChange={setCompanyWideScope}
            activeBranchName={activeBranchName}
            activeBranchId={activeBranchId}
            availableCurrencies={trendData?.availableCurrencies ?? []}
            chartCurrency={trendData?.chartCurrency ?? selectedCurrency ?? "NPR"}
            onCurrencyChange={setSelectedCurrency}
          />

          {invalidDateOrder && (
            <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 p-3 text-xs font-medium text-amber-800 dark:text-amber-300">
              Start date cannot be after end date. Adjust the period range to refresh analytics.
            </div>
          )}

          {branchReady && trendsError && (
            <ReportErrorBanner
              error={trendsErrorObj}
              fallbackMessage="Could not load procurement trend analytics."
              onRetry={() => void refetchTrends()}
            />
          )}

          <ProcurementTrendKpiGrid
            kpis={trendData?.kpis}
            isLoading={trendsLoading}
            branchReady={branchReady}
          />

          {branchReady && (
            <>
              <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
                <SpendFlowTrendChart
                  series={trendData?.spendFlowSeries ?? []}
                  currency={trendData?.chartCurrency ?? "NPR"}
                  isLoading={trendsLoading}
                />
                <LifecycleFunnelCard
                  stages={trendData?.lifecycleFunnel ?? []}
                  isLoading={trendsLoading}
                />
              </div>

              {breakdownsError ? (
                <ReportErrorBanner
                  error={breakdownsErrorObj}
                  fallbackMessage="Could not load supplier, item, and cost breakdowns."
                  onRetry={() => void refetchBreakdowns()}
                />
              ) : (
                <>
                  <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
                    <SupplierScorecardCard
                      suppliers={breakdownsData?.topSuppliers ?? []}
                      totalBilledSpend={breakdownsData?.totalBilledSpend ?? 0}
                      currency={
                        breakdownsData?.chartCurrency ??
                        trendData?.chartCurrency ??
                        "NPR"
                      }
                      authorized={canViewInvoices || canViewOrders}
                      isLoading={breakdownsLoading}
                    />
                    <ItemWarehouseSpendCard
                      topItems={breakdownsData?.topItems ?? []}
                      warehouses={breakdownsData?.warehouses ?? []}
                      landedCost={breakdownsData?.landedCost}
                      currency={
                        breakdownsData?.chartCurrency ??
                        trendData?.chartCurrency ??
                        "NPR"
                      }
                      invoicesAuthorized={canViewInvoices}
                      receiptsAuthorized={canViewReceipts}
                      isLoading={breakdownsLoading}
                    />
                  </div>

                  <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
                    <ApAgingTaxMixCard
                      apAging={breakdownsData?.apAging ?? []}
                      taxAndSettlement={breakdownsData?.taxAndSettlement}
                      currency={
                        breakdownsData?.chartCurrency ??
                        trendData?.chartCurrency ??
                        "NPR"
                      }
                      invoicesAuthorized={canViewInvoices}
                      isLoading={breakdownsLoading}
                    />
                    <ThreeWayVarianceCard
                      variances={breakdownsData?.threeWayVariances ?? []}
                      authorized={
                        canViewInvoices && canViewReceipts && canViewOrders
                      }
                      isLoading={breakdownsLoading}
                    />
                  </div>
                </>
              )}

              {intelligenceError ? (
                <ReportErrorBanner
                  error={intelligenceErrorObj}
                  fallbackMessage="Could not load forecasting, price creep, and risk intelligence."
                  onRetry={() => void refetchIntelligence()}
                />
              ) : (
                <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
                  <ForecastBurnRateCard
                    forecast={intelligenceData?.forecast}
                    branchBurnRates={intelligenceData?.branchBurnRates ?? []}
                    availableBranches={availableBranches}
                    currency={
                      intelligenceData?.chartCurrency ??
                      trendData?.chartCurrency ??
                      "NPR"
                    }
                    authorized={canViewReqs || canViewOrders || canViewInvoices}
                    isLoading={intelligenceLoading}
                  />
                  <AnomalyDriftInsightsCard
                    insightAlerts={intelligenceData?.insightAlerts ?? []}
                    priceCreepAlerts={intelligenceData?.priceCreepAlerts ?? []}
                    leadTimeDriftAlerts={
                      intelligenceData?.leadTimeDriftAlerts ?? []
                    }
                    currency={
                      intelligenceData?.chartCurrency ??
                      trendData?.chartCurrency ??
                      "NPR"
                    }
                    invoicesAuthorized={canViewInvoices}
                    leadDriftAuthorized={canViewOrders && canViewReceipts}
                    isLoading={intelligenceLoading}
                  />
                </div>
              )}

              {exceptionsError ? (
                <ReportErrorBanner
                  error={exceptionsErrorObj}
                  fallbackMessage="Could not load procurement exception queues."
                  onRetry={() => void refetchExceptions()}
                />
              ) : (
                <ProcurementExceptionsPanel
                  data={exceptionsData}
                  isLoading={exceptionsLoading}
                />
              )}
            </>
          )}
        </div>
      )}

      {/* ===================================================================== */}
      {/* MODE 2: LIVE WORK QUEUES (HARDENED OPERATIONAL SNAPSHOT)              */}
      {/* ===================================================================== */}
      {mode === "queues" && (
        <div className="space-y-6">
          {branchReady && summaryError && (
            <ReportErrorBanner
              error={summaryErrorObj}
              fallbackMessage="Could not load procurement overview summary."
              onRetry={() => void refetchSummary()}
            />
          )}

          {branchReady && !summaryLoading && hasOperationalAlerts && (
            <div className="flex flex-col gap-2 rounded-xl border border-amber-500/40 bg-amber-500/10 p-3.5 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex items-start gap-2.5">
                <AlertTriangle className="mt-0.5 size-4 shrink-0 text-amber-600 dark:text-amber-400" />
                <div className="space-y-0.5 text-xs">
                  <p className="font-semibold text-foreground">
                    Operational Attention Needed
                  </p>
                  <div className="flex flex-wrap gap-x-4 gap-y-1 text-muted-foreground">
                    {overdueDeliveriesCount > 0 && (
                      <Link
                        href="/purchase-orders"
                        className="font-medium text-amber-800 underline-offset-2 hover:underline dark:text-amber-300"
                      >
                        {overdueDeliveriesCount} overdue PO{" "}
                        {overdueDeliveriesCount === 1
                          ? "delivery"
                          : "deliveries"}
                      </Link>
                    )}
                    {overdueInvoicesCount > 0 && (
                      <Link
                        href="/purchase-invoices"
                        className="font-medium text-destructive underline-offset-2 hover:underline"
                      >
                        {overdueInvoicesCount} overdue supplier{" "}
                        {overdueInvoicesCount === 1 ? "bill" : "bills"} (
                        {formatBucketTotals(
                          invSummary?.overdueBalanceByCurrency
                        )}
                        )
                      </Link>
                    )}
                    {failedStockPostsCount > 0 && (
                      <Link
                        href={
                          grnSummary?.failedOrPendingStockPostCount
                            ? "/goods-receipts"
                            : "/purchase-returns"
                        }
                        className="font-medium text-amber-800 underline-offset-2 hover:underline dark:text-amber-300"
                      >
                        {failedStockPostsCount} pending/failed inventory stock{" "}
                        {failedStockPostsCount === 1 ? "post" : "posts"}
                      </Link>
                    )}
                  </div>
                </div>
              </div>
            </div>
          )}

          {/* Primary KPI Metric Cards */}
          <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-6">
            <Link
              href="/purchase-requisitions"
              className="group relative flex flex-col justify-between rounded-xl border border-border/80 bg-card p-4 transition-all hover:-translate-y-0.5 hover:border-amber-500/50 hover:shadow-md"
            >
              <div>
                <div className="flex items-center justify-between">
                  <span className="text-xs font-medium text-muted-foreground">
                    Pending Approval
                  </span>
                  <div className="flex size-7 items-center justify-center rounded-lg bg-amber-500/10 text-amber-600 dark:text-amber-400">
                    <Inbox className="size-4" />
                  </div>
                </div>
                <div className="mt-2 text-2xl font-bold tracking-tight text-foreground">
                  {!branchReady ? (
                    "—"
                  ) : summaryLoading ? (
                    <Skeleton className="h-8 w-14" />
                  ) : reqSummary?.authorized ? (
                    reqSummary.pendingApprovalCount
                  ) : (
                    <Lock className="size-5 text-muted-foreground/60" />
                  )}
                </div>
              </div>
              <div className="mt-3 flex items-center justify-between border-t border-border/50 pt-2 text-[11px] text-muted-foreground group-hover:text-foreground">
                <span>
                  {reqSummary?.authorized
                    ? "Submitted PRs awaiting decision"
                    : "Requires PR view permission"}
                </span>
                <ArrowUpRight className="size-3.5 opacity-60 transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5" />
              </div>
            </Link>

            <Link
              href="/purchase-orders"
              className="group relative flex flex-col justify-between rounded-xl border border-border/80 bg-card p-4 transition-all hover:-translate-y-0.5 hover:border-emerald-500/50 hover:shadow-md"
            >
              <div>
                <div className="flex items-center justify-between">
                  <span className="text-xs font-medium text-muted-foreground">
                    Approved Demand
                  </span>
                  <div className="flex size-7 items-center justify-center rounded-lg bg-emerald-500/10 text-emerald-600 dark:text-emerald-400">
                    <FileCheck className="size-4" />
                  </div>
                </div>
                <div className="mt-2 text-2xl font-bold tracking-tight text-foreground">
                  {!branchReady ? (
                    "—"
                  ) : summaryLoading ? (
                    <Skeleton className="h-8 w-14" />
                  ) : reqSummary?.authorized ? (
                    reqSummary.approvedReadyForPoCount
                  ) : (
                    <Lock className="size-5 text-muted-foreground/60" />
                  )}
                </div>
              </div>
              <div className="mt-3 flex items-center justify-between gap-1 border-t border-border/50 pt-2 text-[11px] text-muted-foreground group-hover:text-foreground">
                <span className="truncate">
                  {reqSummary?.authorized
                    ? reqSummary.approvedReadyForPoCount > 0
                      ? formatBucketTotals(reqSummary.approvedValueByCurrency)
                      : "Ready for PO issue"
                    : "Restricted"}
                </span>
                <ArrowUpRight className="size-3.5 shrink-0 opacity-60 transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5" />
              </div>
            </Link>

            <Link
              href="/purchase-orders"
              className="group relative flex flex-col justify-between rounded-xl border border-border/80 bg-card p-4 transition-all hover:-translate-y-0.5 hover:border-sky-500/50 hover:shadow-md"
            >
              <div>
                <div className="flex items-center justify-between">
                  <span className="text-xs font-medium text-muted-foreground">
                    Purchase Orders
                  </span>
                  <div className="flex size-7 items-center justify-center rounded-lg bg-sky-500/10 text-sky-600 dark:text-sky-400">
                    <ShoppingCart className="size-4" />
                  </div>
                </div>
                <div className="mt-2 text-2xl font-bold tracking-tight text-foreground">
                  {!branchReady ? (
                    "—"
                  ) : summaryLoading ? (
                    <Skeleton className="h-8 w-14" />
                  ) : poSummary?.authorized ? (
                    poSummary.totalCount
                  ) : (
                    <Lock className="size-5 text-muted-foreground/60" />
                  )}
                </div>
              </div>
              <div className="mt-3 flex items-center justify-between gap-1 border-t border-border/50 pt-2 text-[11px] text-muted-foreground group-hover:text-foreground">
                <span className="truncate">
                  {poSummary?.authorized
                    ? `${poSummary.activeCount} active · ${formatBucketTotals(poSummary.committedValueByCurrency, "No spend")}`
                    : "Requires PO view"}
                </span>
                <ArrowUpRight className="size-3.5 shrink-0 opacity-60 transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5" />
              </div>
            </Link>

            <Link
              href="/goods-receipts"
              className="group relative flex flex-col justify-between rounded-xl border border-border/80 bg-card p-4 transition-all hover:-translate-y-0.5 hover:border-teal-500/50 hover:shadow-md"
            >
              <div>
                <div className="flex items-center justify-between">
                  <span className="text-xs font-medium text-muted-foreground">
                    Goods Receipts
                  </span>
                  <div className="flex size-7 items-center justify-center rounded-lg bg-teal-500/10 text-teal-600 dark:text-teal-400">
                    <Truck className="size-4" />
                  </div>
                </div>
                <div className="mt-2 text-2xl font-bold tracking-tight text-foreground">
                  {!branchReady ? (
                    "—"
                  ) : summaryLoading ? (
                    <Skeleton className="h-8 w-14" />
                  ) : grnSummary?.authorized ? (
                    grnSummary.totalCount
                  ) : (
                    <Lock className="size-5 text-muted-foreground/60" />
                  )}
                </div>
              </div>
              <div className="mt-3 flex items-center justify-between gap-1 border-t border-border/50 pt-2 text-[11px] text-muted-foreground group-hover:text-foreground">
                <span className="truncate">
                  {grnSummary?.authorized
                    ? `${poSummary?.authorized ? `${poSummary.awaitingDeliveryCount} awaiting delivery · ` : ""}${formatBucketTotals(grnSummary.receivedValueByCurrency, "No receipts")}`
                    : "Requires GRN view"}
                </span>
                <ArrowUpRight className="size-3.5 shrink-0 opacity-60 transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5" />
              </div>
            </Link>

            <div className="group relative flex flex-col justify-between rounded-xl border border-border/80 bg-card p-4 transition-all hover:-translate-y-0.5 hover:border-rose-500/50 hover:shadow-md">
              <div>
                <Link href="/purchase-invoices" className="block focus-visible:outline-none">
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-medium text-muted-foreground">
                      Unpaid Invoices
                    </span>
                    <div className="flex size-7 items-center justify-center rounded-lg bg-rose-500/10 text-rose-600 dark:text-rose-400">
                      <CreditCard className="size-4" />
                    </div>
                  </div>
                  <div className="mt-2 flex items-baseline gap-2 text-2xl font-bold tracking-tight text-foreground">
                    {!branchReady ? (
                      "—"
                    ) : summaryLoading ? (
                      <Skeleton className="h-8 w-14" />
                    ) : invSummary?.authorized ? (
                      <>
                        <span>{invSummary.unpaidCount}</span>
                        {invSummary.overdueCount > 0 && (
                          <span className="rounded bg-destructive/10 px-1.5 py-0.5 text-[10px] font-semibold text-destructive">
                            {invSummary.overdueCount} overdue
                          </span>
                        )}
                      </>
                    ) : (
                      <Lock className="size-5 text-muted-foreground/60" />
                    )}
                  </div>
                </Link>
                {!summaryLoading &&
                  invSummary?.authorized &&
                  ((invSummary.over180Count ?? 0) > 0 ||
                    (invSummary.over180BalanceByCurrency?.length ?? 0) > 0) && (
                    <Link
                      href="/reports/aging/payables"
                      className="mt-1.5 inline-flex max-w-full flex-wrap items-center gap-1 rounded bg-amber-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-amber-900 hover:bg-amber-500/25 dark:text-amber-300"
                    >
                      <span className="truncate">
                        {formatBucketTotals(invSummary.over180BalanceByCurrency)} over 180 days
                      </span>
                      <span className="shrink-0 underline">• View</span>
                    </Link>
                  )}
              </div>
              <Link
                href="/purchase-invoices"
                className="mt-3 flex items-center justify-between gap-1 border-t border-border/50 pt-2 text-[11px] text-muted-foreground group-hover:text-foreground"
              >
                <span className="truncate">
                  {invSummary?.authorized
                    ? `Payable: ${formatBucketTotals(invSummary.unpaidBalanceByCurrency)}`
                    : "Requires invoice view"}
                </span>
                <ArrowUpRight className="size-3.5 shrink-0 opacity-60 transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5" />
              </Link>
            </div>

            <Link
              href={canViewSuppliers ? "/suppliers" : "/purchase-returns"}
              className="group relative flex flex-col justify-between rounded-xl border border-border/80 bg-card p-4 transition-all hover:-translate-y-0.5 hover:border-purple-500/50 hover:shadow-md"
            >
              <div>
                <div className="flex items-center justify-between">
                  <span className="text-xs font-medium text-muted-foreground">
                    {canViewSuppliers ? "Suppliers" : "Debit Notes"}
                  </span>
                  <div className="flex size-7 items-center justify-center rounded-lg bg-purple-500/10 text-purple-600 dark:text-purple-400">
                    {canViewSuppliers ? (
                      <Building2 className="size-4" />
                    ) : (
                      <RotateCcw className="size-4" />
                    )}
                  </div>
                </div>
                <div className="mt-2 text-2xl font-bold tracking-tight text-foreground">
                  {!branchReady ? (
                    "—"
                  ) : canViewSuppliers ? (
                    suppliersLoading ? (
                      <Skeleton className="h-8 w-14" />
                    ) : (
                      (suppliersData?.totalElements ?? 0)
                    )
                  ) : summaryLoading ? (
                    <Skeleton className="h-8 w-14" />
                  ) : retSummary?.authorized ? (
                    retSummary.totalCount
                  ) : (
                    <Lock className="size-5 text-muted-foreground/60" />
                  )}
                </div>
              </div>
              <div className="mt-3 flex items-center justify-between gap-1 border-t border-border/50 pt-2 text-[11px] text-muted-foreground group-hover:text-foreground">
                <span className="truncate">
                  {canViewSuppliers
                    ? retSummary?.authorized
                      ? `${retSummary.totalCount} debit notes`
                      : "Registered vendors"
                    : "Purchase returns"}
                </span>
                <ArrowUpRight className="size-3.5 shrink-0 opacity-60 transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5" />
              </div>
            </Link>
          </div>

          {/* Procurement Process Lifecycle Pipeline Banner */}
          <div className="rounded-2xl border border-border/80 bg-gradient-to-r from-muted/60 via-card to-muted/40 p-4 sm:p-5">
            <div className="mb-3 flex items-center justify-between">
              <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                <Layers className="size-4 text-primary" />
                <span>Procurement Lifecycle Summary</span>
              </div>
            </div>

            <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-5">
              <Link
                href="/purchase-requisitions"
                className="group flex flex-col rounded-xl border border-border/70 bg-card/80 p-3 transition-colors hover:border-primary/50"
              >
                <span className="text-[10px] font-semibold uppercase text-muted-foreground">
                  Step 1: Demand
                </span>
                <span className="text-sm font-semibold text-foreground group-hover:text-primary">
                  Requisitions
                </span>
                <span className="mt-1 font-mono text-xs text-muted-foreground">
                  {!branchReady
                    ? "—"
                    : summaryLoading
                      ? "…"
                      : reqSummary?.authorized
                        ? `${reqSummary.totalCount} Raised`
                        : "Restricted"}
                </span>
              </Link>

              <Link
                href="/purchase-orders"
                className="group flex flex-col rounded-xl border border-border/70 bg-card/80 p-3 transition-colors hover:border-primary/50"
              >
                <span className="text-[10px] font-semibold uppercase text-muted-foreground">
                  Step 2: Commit
                </span>
                <span className="text-sm font-semibold text-foreground group-hover:text-primary">
                  Purchase Orders
                </span>
                <span className="mt-1 font-mono text-xs text-muted-foreground">
                  {!branchReady
                    ? "—"
                    : summaryLoading
                      ? "…"
                      : poSummary?.authorized
                        ? `${poSummary.totalCount} Issued`
                        : "Restricted"}
                </span>
              </Link>

              <Link
                href="/goods-receipts"
                className="group flex flex-col rounded-xl border border-border/70 bg-card/80 p-3 transition-colors hover:border-primary/50"
              >
                <span className="text-[10px] font-semibold uppercase text-muted-foreground">
                  Step 3: Land
                </span>
                <span className="text-sm font-semibold text-foreground group-hover:text-primary">
                  Goods Receipts
                </span>
                <span className="mt-1 font-mono text-xs text-muted-foreground">
                  {!branchReady
                    ? "—"
                    : summaryLoading
                      ? "…"
                      : grnSummary?.authorized
                        ? `${grnSummary.totalCount} Delivered`
                        : "Restricted"}
                </span>
              </Link>

              <Link
                href="/purchase-invoices"
                className="group flex flex-col rounded-xl border border-border/70 bg-card/80 p-3 transition-colors hover:border-primary/50"
              >
                <span className="text-[10px] font-semibold uppercase text-muted-foreground">
                  Step 4: Match
                </span>
                <span className="text-sm font-semibold text-foreground group-hover:text-primary">
                  Purchase Invoices
                </span>
                <span className="mt-1 font-mono text-xs text-muted-foreground">
                  {!branchReady
                    ? "—"
                    : summaryLoading
                      ? "…"
                      : invSummary?.authorized
                        ? `${invSummary.totalCount} Invoiced`
                        : "Restricted"}
                </span>
              </Link>

              <Link
                href="/supplier-payments"
                className="group flex flex-col rounded-xl border border-border/70 bg-card/80 p-3 transition-colors hover:border-primary/50"
              >
                <span className="text-[10px] font-semibold uppercase text-muted-foreground">
                  Step 5: Settle
                </span>
                <span className="text-sm font-semibold text-foreground group-hover:text-primary">
                  Supplier Payments
                </span>
                <span className="mt-1 truncate font-mono text-xs text-muted-foreground">
                  {!branchReady
                    ? "—"
                    : summaryLoading
                      ? "…"
                      : paySummary?.authorized
                        ? `${paySummary.postedCount} Paid${
                            paySummary.unallocatedAdvanceByCurrency.length > 0
                              ? ` · Adv: ${formatBucketTotals(paySummary.unallocatedAdvanceByCurrency)}`
                              : ""
                          }`
                        : "Restricted"}
                </span>
              </Link>
            </div>
          </div>

          {/* Action Center */}
          {availableTabs.length > 0 && (
            <Card className="border-border/80 shadow-sm">
              <CardHeader className="border-b border-border/60 pb-3">
                <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                  <div>
                    <CardTitle className="text-base font-semibold tracking-tight sm:text-lg">
                      Procurement Action Center
                    </CardTitle>
                    <CardDescription className="text-xs text-muted-foreground">
                      Real-time active queues across approvals, orders,
                      deliveries, payables, and debit notes.
                    </CardDescription>
                  </div>

                  <Tabs
                    value={activeTab}
                    onValueChange={(val) => setActiveTab(val as ActionTab)}
                    className="w-full sm:w-auto"
                  >
                    <TabsList className="flex h-auto w-full flex-wrap sm:w-auto">
                      {canDecideInbox && (
                        <TabsTrigger value="approvals" className="text-xs">
                          Approvals
                          {(inboxData?.totalElements ??
                            reqSummary?.pendingApprovalCount ??
                            0) > 0 &&
                            ` (${inboxData?.totalElements ?? reqSummary?.pendingApprovalCount})`}
                        </TabsTrigger>
                      )}
                      {canViewOrders && (
                        <TabsTrigger value="orders" className="text-xs">
                          Orders
                        </TabsTrigger>
                      )}
                      {canViewInvoices && (
                        <TabsTrigger value="invoices" className="text-xs">
                          Invoices
                          {(invSummary?.unpaidCount ?? 0) > 0 &&
                            ` (${invSummary?.unpaidCount})`}
                        </TabsTrigger>
                      )}
                      {canViewReceipts && (
                        <TabsTrigger value="receipts" className="text-xs">
                          Receipts
                        </TabsTrigger>
                      )}
                      {canViewReturns && (
                        <TabsTrigger value="returns" className="text-xs">
                          Returns
                          {(retSummary?.pendingActionCount ?? 0) > 0 &&
                            ` (${retSummary?.pendingActionCount})`}
                        </TabsTrigger>
                      )}
                    </TabsList>
                  </Tabs>
                </div>
              </CardHeader>

              <CardContent className="p-0">
                {!branchReady ? (
                  <div className="p-6 text-center text-xs text-muted-foreground">
                    Select a branch in the header switcher to inspect branch
                    action queues.
                  </div>
                ) : activeTabError ? (
                  <div className="p-4">
                    <ReportErrorBanner
                      error={activeTabError.error}
                      fallbackMessage="Could not load items for this procurement queue."
                      onRetry={() => void activeTabError.retry()}
                    />
                  </div>
                ) : (
                  <>
                    {activeTab === "approvals" && (
                      <div className="divide-y divide-border/60">
                        {inboxLoading ? (
                          <div className="space-y-3 p-4">
                            <Skeleton className="h-12 w-full" />
                            <Skeleton className="h-12 w-full" />
                            <Skeleton className="h-12 w-full" />
                          </div>
                        ) : (inboxData?.content ?? []).length === 0 ? (
                          <div className="flex flex-col items-center justify-center p-8 text-center text-muted-foreground">
                            <CheckCircle2 className="size-10 text-emerald-500/60" />
                            <p className="mt-2 text-sm font-medium text-foreground">
                              All Requisitions Handled
                            </p>
                            <p className="text-xs text-muted-foreground">
                              There are no purchase requisitions assigned to you
                              awaiting approval.
                            </p>
                          </div>
                        ) : (
                          (inboxData?.content ?? []).map((req) => (
                            <div
                              key={req.id}
                              className="flex flex-col justify-between gap-3 p-4 transition-colors hover:bg-muted/40 sm:flex-row sm:items-center"
                            >
                              <div className="space-y-1">
                                <div className="flex items-center gap-2">
                                  <span className="font-mono text-xs font-semibold text-foreground sm:text-sm">
                                    {req.prNumber}
                                  </span>
                                  <RequisitionStatusBadge status={req.status} />
                                  {req.priority && (
                                    <span className="rounded bg-muted px-1.5 py-0.5 text-[10px] font-medium text-muted-foreground">
                                      {req.priority}
                                    </span>
                                  )}
                                </div>
                                <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
                                  <span>
                                    Requested by: User #{req.requestedBy}
                                  </span>
                                  {req.branchId && (
                                    <span>• Branch #{req.branchId}</span>
                                  )}
                                  {req.requestDate && (
                                    <span>• Date: {req.requestDate}</span>
                                  )}
                                </div>
                              </div>

                              <div className="flex items-center justify-between gap-4 sm:justify-end">
                                <div className="text-left sm:text-right">
                                  <div className="font-mono text-xs font-semibold text-foreground sm:text-sm">
                                    {formatMoney(
                                      req.estimatedTotalAmount,
                                      req.currency
                                    )}
                                  </div>
                                  <span className="text-[11px] text-muted-foreground">
                                    Estimated Amount
                                  </span>
                                </div>

                                <Button
                                  asChild
                                  size="sm"
                                  variant="outline"
                                  className="h-8 gap-1 text-xs"
                                >
                                  <Link href="/purchase-requisitions">
                                    <span>Review</span>
                                    <ArrowRight className="size-3" />
                                  </Link>
                                </Button>
                              </div>
                            </div>
                          ))
                        )}

                        <div className="p-3 text-center sm:text-right">
                          <Button
                            asChild
                            variant="ghost"
                            size="sm"
                            className="text-xs text-primary"
                          >
                            <Link href="/purchase-requisitions">
                              View All Requisitions{" "}
                              <ArrowRight className="ml-1 size-3" />
                            </Link>
                          </Button>
                        </div>
                      </div>
                    )}

                    {activeTab === "orders" && (
                      <div className="divide-y divide-border/60">
                        {ordersLoading ? (
                          <div className="space-y-3 p-4">
                            <Skeleton className="h-12 w-full" />
                            <Skeleton className="h-12 w-full" />
                          </div>
                        ) : (ordersData?.content ?? []).length === 0 ? (
                          <div className="flex flex-col items-center justify-center p-8 text-center text-muted-foreground">
                            <ShoppingCart className="size-10 opacity-30" />
                            <p className="mt-2 text-sm font-medium text-foreground">
                              No Purchase Orders Found
                            </p>
                            <p className="text-xs text-muted-foreground">
                              Convert approved requisitions into orders to see
                              them here.
                            </p>
                          </div>
                        ) : (
                          (ordersData?.content ?? []).map((po) => (
                            <div
                              key={po.id}
                              className="flex flex-col justify-between gap-3 p-4 transition-colors hover:bg-muted/40 sm:flex-row sm:items-center"
                            >
                              <div className="space-y-1">
                                <div className="flex items-center gap-2">
                                  <span className="font-mono text-xs font-semibold text-foreground sm:text-sm">
                                    {po.poNumber}
                                  </span>
                                  <PurchaseOrderStatusBadge
                                    status={po.status}
                                  />
                                  <span className="truncate rounded bg-muted/80 px-1.5 py-0.5 text-xs text-foreground">
                                    {po.supplierName}
                                  </span>
                                </div>
                                <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
                                  <span>Order Date: {po.orderDate}</span>
                                  {po.warehouseName && (
                                    <span>• Target: {po.warehouseName}</span>
                                  )}
                                  {po.reference && (
                                    <span>• Ref: {po.reference}</span>
                                  )}
                                </div>
                              </div>

                              <div className="flex items-center justify-between gap-4 sm:justify-end">
                                <div className="text-left sm:text-right">
                                  <div className="font-mono text-xs font-semibold text-foreground sm:text-sm">
                                    {formatMoney(po.totalAmount, po.currency)}
                                  </div>
                                  <span className="text-[11px] text-muted-foreground">
                                    Outstanding:{" "}
                                    {formatMoney(
                                      po.outstandingAmount,
                                      po.currency
                                    )}
                                  </span>
                                </div>

                                <Button
                                  asChild
                                  size="sm"
                                  variant="outline"
                                  className="h-8 gap-1 text-xs"
                                >
                                  <Link href="/purchase-orders">
                                    <span>Details</span>
                                    <ArrowRight className="size-3" />
                                  </Link>
                                </Button>
                              </div>
                            </div>
                          ))
                        )}

                        <div className="p-3 text-center sm:text-right">
                          <Button
                            asChild
                            variant="ghost"
                            size="sm"
                            className="text-xs text-primary"
                          >
                            <Link href="/purchase-orders">
                              View All Purchase Orders{" "}
                              <ArrowRight className="ml-1 size-3" />
                            </Link>
                          </Button>
                        </div>
                      </div>
                    )}

                    {activeTab === "invoices" && (
                      <div className="divide-y divide-border/60">
                        {outstandingLoading ? (
                          <div className="space-y-3 p-4">
                            <Skeleton className="h-12 w-full" />
                            <Skeleton className="h-12 w-full" />
                          </div>
                        ) : (outstandingInvoicesData?.content ?? []).length ===
                          0 ? (
                          <div className="flex flex-col items-center justify-center p-8 text-center text-muted-foreground">
                            <CheckCircle2 className="size-10 text-emerald-500/60" />
                            <p className="mt-2 text-sm font-medium text-foreground">
                              No Outstanding Invoices
                            </p>
                            <p className="text-xs text-muted-foreground">
                              All supplier invoices are settled and up to date.
                            </p>
                          </div>
                        ) : (
                          (outstandingInvoicesData?.content ?? []).map(
                            (inv) => {
                              const overdue = isOverdue(
                                inv.dueDate,
                                inv.status
                              );
                              return (
                                <div
                                  key={inv.id}
                                  className="flex flex-col justify-between gap-3 p-4 transition-colors hover:bg-muted/40 sm:flex-row sm:items-center"
                                >
                                  <div className="space-y-1">
                                    <div className="flex flex-wrap items-center gap-2">
                                      <span className="font-mono text-xs font-semibold text-foreground sm:text-sm">
                                        {inv.invoiceNumber}
                                      </span>
                                      <PurchaseInvoiceStatusBadge
                                        status={inv.status}
                                      />
                                      {overdue && (
                                        <span className="rounded bg-destructive/10 px-1.5 py-0.5 text-[10px] font-semibold text-destructive">
                                          Overdue
                                        </span>
                                      )}
                                      <span className="truncate text-xs font-medium text-foreground">
                                        {inv.supplierName}
                                      </span>
                                    </div>
                                    <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
                                      <span>
                                        Invoice Date: {inv.invoiceDate}
                                      </span>
                                      {inv.dueDate && (
                                        <span
                                          className={cn(
                                            overdue &&
                                              "font-medium text-destructive"
                                          )}
                                        >
                                          • Due: {inv.dueDate}
                                        </span>
                                      )}
                                      {inv.poNumber && (
                                        <span>• PO: {inv.poNumber}</span>
                                      )}
                                    </div>
                                  </div>

                                  <div className="flex items-center justify-between gap-4 sm:justify-end">
                                    <div className="text-left sm:text-right">
                                      <div className="font-mono text-xs font-semibold text-destructive sm:text-sm">
                                        {formatMoney(
                                          inv.balanceAmount,
                                          inv.currency
                                        )}
                                      </div>
                                      <span className="text-[11px] text-muted-foreground">
                                        Total:{" "}
                                        {formatMoney(
                                          inv.totalAmount,
                                          inv.currency
                                        )}
                                      </span>
                                    </div>

                                    <Button
                                      asChild
                                      size="sm"
                                      variant="outline"
                                      className="h-8 gap-1 text-xs"
                                    >
                                      <Link href="/purchase-invoices">
                                        <span>Settle</span>
                                        <ArrowRight className="size-3" />
                                      </Link>
                                    </Button>
                                  </div>
                                </div>
                              );
                            }
                          )
                        )}

                        <div className="p-3 text-center sm:text-right">
                          <Button
                            asChild
                            variant="ghost"
                            size="sm"
                            className="text-xs text-primary"
                          >
                            <Link href="/purchase-invoices">
                              View All Purchase Invoices{" "}
                              <ArrowRight className="ml-1 size-3" />
                            </Link>
                          </Button>
                        </div>
                      </div>
                    )}

                    {activeTab === "receipts" && (
                      <div className="divide-y divide-border/60">
                        {receiptsLoading ? (
                          <div className="space-y-3 p-4">
                            <Skeleton className="h-12 w-full" />
                            <Skeleton className="h-12 w-full" />
                          </div>
                        ) : (receiptsData?.content ?? []).length === 0 ? (
                          <div className="flex flex-col items-center justify-center p-8 text-center text-muted-foreground">
                            <Truck className="size-10 opacity-30" />
                            <p className="mt-2 text-sm font-medium text-foreground">
                              No Goods Receipts Recorded
                            </p>
                            <p className="text-xs text-muted-foreground">
                              Record goods receipts against purchase orders when
                              items arrive.
                            </p>
                          </div>
                        ) : (
                          (receiptsData?.content ?? []).map((grn) => (
                            <div
                              key={grn.id}
                              className="flex flex-col justify-between gap-3 p-4 transition-colors hover:bg-muted/40 sm:flex-row sm:items-center"
                            >
                              <div className="space-y-1">
                                <div className="flex flex-wrap items-center gap-2">
                                  <span className="font-mono text-xs font-semibold text-foreground sm:text-sm">
                                    {grn.grnNumber}
                                  </span>
                                  <span className="rounded bg-primary/10 px-1.5 py-0.5 text-xs font-medium text-primary">
                                    PO #{grn.poNumber}
                                  </span>
                                  {grn.stockPostStatus &&
                                    grn.stockPostStatus !== "POSTED" && (
                                      <span className="rounded bg-amber-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-amber-700 dark:text-amber-300">
                                        Stock: {grn.stockPostStatus}
                                      </span>
                                    )}
                                  <span className="truncate text-xs font-medium text-foreground">
                                    {grn.supplierName}
                                  </span>
                                </div>
                                <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
                                  <span>Receipt Date: {grn.receiptDate}</span>
                                  {grn.warehouseName && (
                                    <span>
                                      • Landed at: {grn.warehouseName}
                                    </span>
                                  )}
                                  {grn.deliveryChallanNo && (
                                    <span>
                                      • Challan: {grn.deliveryChallanNo}
                                    </span>
                                  )}
                                </div>
                              </div>

                              <div className="flex items-center justify-between gap-4 sm:justify-end">
                                <div className="text-left sm:text-right">
                                  <div className="font-mono text-xs font-semibold text-foreground sm:text-sm">
                                    {formatMoney(
                                      grn.receivedAmount,
                                      grn.currency
                                    )}
                                  </div>
                                  <span className="text-[11px] text-muted-foreground">
                                    Received Value
                                  </span>
                                </div>

                                <Button
                                  asChild
                                  size="sm"
                                  variant="outline"
                                  className="h-8 gap-1 text-xs"
                                >
                                  <Link href="/goods-receipts">
                                    <span>Details</span>
                                    <ArrowRight className="size-3" />
                                  </Link>
                                </Button>
                              </div>
                            </div>
                          ))
                        )}

                        <div className="p-3 text-center sm:text-right">
                          <Button
                            asChild
                            variant="ghost"
                            size="sm"
                            className="text-xs text-primary"
                          >
                            <Link href="/goods-receipts">
                              View All Goods Receipts{" "}
                              <ArrowRight className="ml-1 size-3" />
                            </Link>
                          </Button>
                        </div>
                      </div>
                    )}

                    {activeTab === "returns" && (
                      <div className="divide-y divide-border/60">
                        {returnsLoading ? (
                          <div className="space-y-3 p-4">
                            <Skeleton className="h-12 w-full" />
                            <Skeleton className="h-12 w-full" />
                          </div>
                        ) : (returnsData?.content ?? []).length === 0 ? (
                          <div className="flex flex-col items-center justify-center p-8 text-center text-muted-foreground">
                            <RotateCcw className="size-10 opacity-30" />
                            <p className="mt-2 text-sm font-medium text-foreground">
                              No Purchase Returns Recorded
                            </p>
                            <p className="text-xs text-muted-foreground">
                              Debit notes issued against purchase invoices will
                              appear here.
                            </p>
                          </div>
                        ) : (
                          (returnsData?.content ?? []).map((ret) => (
                            <div
                              key={ret.id}
                              className="flex flex-col justify-between gap-3 p-4 transition-colors hover:bg-muted/40 sm:flex-row sm:items-center"
                            >
                              <div className="space-y-1">
                                <div className="flex flex-wrap items-center gap-2">
                                  <span className="font-mono text-xs font-semibold text-foreground sm:text-sm">
                                    {ret.debitNoteNumber}
                                  </span>
                                  <PurchaseReturnStatusBadge
                                    status={ret.status}
                                  />
                                  {ret.stockPostStatus !== "POSTED" &&
                                    ret.status === "POSTED" && (
                                      <span className="rounded bg-amber-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-amber-700 dark:text-amber-300">
                                        Stock: {ret.stockPostStatus}
                                      </span>
                                    )}
                                  <span className="truncate text-xs font-medium text-foreground">
                                    {ret.supplierName}
                                  </span>
                                </div>
                                <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
                                  <span>Return Date: {ret.returnDate}</span>
                                  <span>• Invoice: {ret.invoiceNumber}</span>
                                  {ret.warehouseName && (
                                    <span>• Warehouse: {ret.warehouseName}</span>
                                  )}
                                </div>
                              </div>

                              <div className="flex items-center justify-between gap-4 sm:justify-end">
                                <div className="text-left sm:text-right">
                                  <div className="font-mono text-xs font-semibold text-foreground sm:text-sm">
                                    {formatMoney(ret.totalAmount, ret.currency)}
                                  </div>
                                  <span className="text-[11px] text-muted-foreground">
                                    Debit Note Value
                                  </span>
                                </div>

                                <Button
                                  asChild
                                  size="sm"
                                  variant="outline"
                                  className="h-8 gap-1 text-xs"
                                >
                                  <Link href="/purchase-returns">
                                    <span>Review</span>
                                    <ArrowRight className="size-3" />
                                  </Link>
                                </Button>
                              </div>
                            </div>
                          ))
                        )}

                        <div className="p-3 text-center sm:text-right">
                          <Button
                            asChild
                            variant="ghost"
                            size="sm"
                            className="text-xs text-primary"
                          >
                            <Link href="/purchase-returns">
                              View All Returns & Debit Notes{" "}
                              <ArrowRight className="ml-1 size-3" />
                            </Link>
                          </Button>
                        </div>
                      </div>
                    )}
                  </>
                )}
              </CardContent>
            </Card>
          )}
        </div>
      )}
    </div>
  );
}
