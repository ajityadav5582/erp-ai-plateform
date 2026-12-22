"use client";

import * as React from "react";
import Link from "next/link";
import {
  ArrowRight,
  BarChart3,
  Clock,
  LayoutGrid,
  Monitor,
  ReceiptText,
  RefreshCw,
  Store,
  UploadCloud,
  UtensilsCrossed,
  WifiOff,
} from "lucide-react";
import { Button } from "@/components/ui/button";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ReportErrorBanner,
} from "@/components/common/branch-scope-status";
import { ScopeTabs, type ScopeTab } from "@/components/common/scope-tabs";
import { useAppSelector } from "@/store/hooks";
import { useSelectedCompany, useSelectedFiscalYear } from "@/config/company-context";
import { useGetCompanyFiscalYearsQuery } from "@/services/company.service";
import { useHasAnyPermission } from "@/hooks/use-permission";
import { useIsHospitalityPos } from "@/config/pos-capabilities";
import { usePosOfflineSync } from "@/hooks/use-pos-offline-sync";
import { useGetMyOpenPosSessionsQuery } from "@/services/pos-session.service";
import { useGetPosTransactionsQuery } from "@/services/pos-transaction.service";
import { useGetCbmsStatusQuery } from "@/services/pos-cbms.service";
import {
  useGetPosBreakdownsQuery,
  useGetPosExceptionsQuery,
  useGetPosIntelligenceQuery,
  useGetPosTrendsQuery,
  type PosAnalyticsGranularity,
} from "@/services/pos-analytics.service";
import {
  PosAnalyticsFilters,
  type PosPeriodPreset,
} from "@/components/pos/analytics/pos-analytics-filters";
import { PosKpiGrid } from "@/components/pos/analytics/pos-kpi-grid";
import { SalesHourlyCharts } from "@/components/pos/analytics/sales-hourly-charts";
import { PaymentMixCard } from "@/components/pos/analytics/payment-mix-card";
import { PosExceptionsPanel } from "@/components/pos/analytics/pos-exceptions-panel";
import { TopItemsTaxCard } from "@/components/pos/analytics/top-items-tax-card";
import { RegisterCashierCard } from "@/components/pos/analytics/register-cashier-card";
import { HospitalityLensCard } from "@/components/pos/analytics/hospitality-lens-card";
import { CounterRetailLensCard } from "@/components/pos/analytics/counter-retail-lens-card";
import { PosForecastSeasonalityCard } from "@/components/pos/analytics/pos-forecast-seasonality-card";
import { PosShrinkageStockoutCard } from "@/components/pos/analytics/pos-shrinkage-stockout-card";
import { formatPosCurrency, formatPosDateTime } from "@/lib/pos-format";
import { bsToAd, safeAdToBs, todayISO } from "@/lib/nepali-date";
import { cn } from "@/lib/utils";

type PosDashboardMode = "analytics" | "operations";

const COMPANY_WIDE_ROLES = new Set(["SUPER_ADMIN", "TENANT_ADMIN", "OWNER"]);

const MODE_TABS: ScopeTab[] = [
  {
    value: "analytics",
    label: "Analytics & Live Pulse",
    icon: BarChart3,
    hint: "Net sales, intraday peak hours, business-type breakdowns, and controls",
  },
  {
    value: "operations",
    label: "Shifts, Terminal & Queues",
    icon: Store,
    hint: "Resume selling, active cash drawers, CBMS outbox, and recent bills",
  },
];

function computePosPresetRange(
  preset: Exclude<PosPeriodPreset, "custom">,
  activeFy?: { startDateAd: string | null; endDateAd: string | null } | null
): { from: string; to: string; granularity: PosAnalyticsGranularity } {
  const to = todayISO();
  const bsToday = safeAdToBs(to);

  if (preset === "today") {
    return { from: to, to, granularity: "DAY" };
  }

  if (preset === "last-7") {
    const start = new Date(`${to}T00:00:00Z`);
    start.setUTCDate(start.getUTCDate() - 6);
    return { from: start.toISOString().slice(0, 10), to, granularity: "DAY" };
  }

  if (preset === "last-30") {
    const start = new Date(`${to}T00:00:00Z`);
    start.setUTCDate(start.getUTCDate() - 29);
    return { from: start.toISOString().slice(0, 10), to, granularity: "DAY" };
  }

  if (preset === "bs-month") {
    if (bsToday) {
      return {
        from: bsToAd(bsToday.year, bsToday.month, 1),
        to,
        granularity: "DAY",
      };
    }
    return { from: `${to.slice(0, 8)}01`, to, granularity: "DAY" };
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
    return { from: `${to.slice(0, 8)}01`, to, granularity: "AD_MONTH" };
  }

  // last-6-months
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

function formatBusinessTypeBadge(businessType: string | null | undefined): string {
  if (!businessType) return "Counter POS";
  return businessType
    .replace(/_/g, " ")
    .toLowerCase()
    .replace(/\b\w/g, (c) => c.toUpperCase());
}

/**
 * POS Analytics & Operations Hub.
 */
export default function PosDashboardPage() {
  const isHospitality = useIsHospitalityPos();
  const selectedCompany = useSelectedCompany();
  const selectedFiscalYear = useSelectedFiscalYear();
  const { data: fiscalYears = [] } = useGetCompanyFiscalYearsQuery(selectedCompany?.id ?? 0, {
    skip: !selectedCompany?.id,
  });
  const activeFiscalYear = React.useMemo(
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
  const canViewCompanyWide = React.useMemo(
    () => roles.some((role) => COMPANY_WIDE_ROLES.has(role)),
    [roles]
  );

  const hasPosAnalyticsRead = useHasAnyPermission([
    "POS_TRANSACTION_VIEW",
    "POS_SESSION_VIEW",
    "POS_REGISTER_VIEW",
  ]);
  const branchReady = activeBranchId != null || canViewCompanyWide;

  const [mode, setMode] = React.useState<PosDashboardMode>("analytics");
  const initialRange = React.useMemo(() => computePosPresetRange("last-7"), []);
  const [preset, setPreset] = React.useState<PosPeriodPreset>("last-7");
  const [fromDate, setFromDate] = React.useState<string>(initialRange.from);
  const [toDate, setToDate] = React.useState<string>(initialRange.to);
  const [granularity, setGranularity] = React.useState<PosAnalyticsGranularity>(
    initialRange.granularity
  );
  const [companyWideScope, setCompanyWideScope] = React.useState<boolean>(false);
  const [selectedCurrency, setSelectedCurrency] = React.useState<string | undefined>(
    undefined
  );

  React.useEffect(() => {
    if (!canViewCompanyWide && companyWideScope) {
      setCompanyWideScope(false);
    } else if (canViewCompanyWide && activeBranchId == null) {
      setCompanyWideScope(true);
    }
  }, [canViewCompanyWide, activeBranchId, companyWideScope]);

  const effectiveCompanyWide =
    canViewCompanyWide && (companyWideScope || activeBranchId == null);
  const invalidDateOrder = Boolean(fromDate && toDate && fromDate > toDate);

  const handlePresetSelect = (next: Exclude<PosPeriodPreset, "custom">) => {
    const computed = computePosPresetRange(next, activeFiscalYear);
    setPreset(next);
    setFromDate(computed.from);
    setToDate(computed.to);
    setGranularity(computed.granularity);
  };

  const { pendingCount: offlinePendingCount, isOnline, isSyncing, syncPendingTransactions } =
    usePosOfflineSync({
      companyId: selectedCompany?.id,
      autoSync: false,
    });

  const {
    data: trendData,
    isLoading: trendsLoading,
    isFetching: trendsFetching,
    isError: trendsError,
    error: trendsErrorObj,
    refetch: refetchTrends,
  } = useGetPosTrendsQuery(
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
        !hasPosAnalyticsRead ||
        !fromDate ||
        !toDate ||
        invalidDateOrder,
    }
  );

  const {
    data: exceptionsData,
    isLoading: exceptionsLoading,
    isFetching: exceptionsFetching,
    isError: exceptionsError,
    error: exceptionsErrorObj,
    refetch: refetchExceptions,
  } = useGetPosExceptionsQuery(
    {
      branchId: effectiveCompanyWide ? null : activeBranchId,
      companyWide: effectiveCompanyWide,
      limit: 10,
    },
    {
      skip: mode !== "analytics" || !branchReady || !hasPosAnalyticsRead,
    }
  );

  const {
    data: breakdownsData,
    isLoading: breakdownsLoading,
    isFetching: breakdownsFetching,
    isError: breakdownsError,
    error: breakdownsErrorObj,
    refetch: refetchBreakdowns,
  } = useGetPosBreakdownsQuery(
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
        !hasPosAnalyticsRead ||
        !fromDate ||
        !toDate ||
        invalidDateOrder,
    }
  );

  const {
    data: intelligenceData,
    isLoading: intelligenceLoading,
    isFetching: intelligenceFetching,
    isError: intelligenceError,
    error: intelligenceErrorObj,
    refetch: refetchIntelligence,
  } = useGetPosIntelligenceQuery(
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
        !hasPosAnalyticsRead ||
        !fromDate ||
        !toDate ||
        invalidDateOrder,
    }
  );

  const {
    data: openSessions,
    isLoading: sessionsLoading,
    isFetching: sessionsFetching,
    refetch: refetchSessions,
  } = useGetMyOpenPosSessionsQuery(undefined, {
    skip: mode !== "operations",
  });

  const {
    data: cbms,
    isLoading: cbmsLoading,
    isFetching: cbmsFetching,
    refetch: refetchCbms,
  } = useGetCbmsStatusQuery(
    effectiveCompanyWide
      ? { companyWide: true }
      : activeBranchId != null
        ? { branchId: activeBranchId }
        : undefined,
    {
      skip: mode !== "operations" || !branchReady,
    }
  );

  const {
    data: recent,
    isLoading: recentLoading,
    isFetching: recentFetching,
    refetch: refetchRecent,
  } = useGetPosTransactionsQuery(
    { size: 5, status: "COMPLETED" },
    { skip: mode !== "operations" }
  );

  const isRefreshing =
    trendsFetching ||
    exceptionsFetching ||
    breakdownsFetching ||
    intelligenceFetching ||
    sessionsFetching ||
    cbmsFetching ||
    recentFetching;

  const handleRefreshAll = () => {
    if (!branchReady) return;
    if (mode === "analytics") {
      if (hasPosAnalyticsRead) {
        void refetchTrends();
        void refetchExceptions();
        void refetchBreakdowns();
        void refetchIntelligence();
      }
      return;
    }
    void refetchSessions();
    void refetchCbms();
    void refetchRecent();
  };

  const dynamicQuickLinks = React.useMemo(
    () => [
      isHospitality
        ? {
            href: "/pos/restaurant",
            label: "Restaurant Terminal",
            description: "Tables, KOT & orders",
            Icon: UtensilsCrossed,
          }
        : {
            href: "/pos/terminal",
            label: "Terminal",
            description: "Ring up a sale",
            Icon: Monitor,
          },
      { href: "/pos/sessions", label: "Sessions", description: "Shifts & cash", Icon: Clock },
      { href: "/pos/transactions", label: "Transactions", description: "Sales & receipts", Icon: ReceiptText },
      { href: "/pos/registers", label: "Registers", description: "Terminals & warehouses", Icon: Store },
      { href: "/pos/quick-items", label: "Quick Items", description: "Terminal grid tiles", Icon: LayoutGrid },
    ],
    [isHospitality]
  );

  const sessions = openSessions ?? [];
  const sales = recent?.content ?? [];
  const chartCurrency =
    trendData?.chartCurrency ??
    breakdownsData?.chartCurrency ??
    selectedCurrency ??
    "NPR";
  const resolvedBusinessType =
    trendData?.businessType ??
    breakdownsData?.businessType ??
    selectedCompany?.businessType ??
    null;
  const hospitalityLensActive =
    breakdownsData?.authorizedSections.hospitality ??
    trendData?.authorizedSections.hospitality ??
    isHospitality;
  const businessTypeBadge = `${
    hospitalityLensActive ? "Hospitality" : "Counter"
  } · ${formatBusinessTypeBadge(resolvedBusinessType)}`;

  return (
    <div className="space-y-6 p-4 md:p-6">
      <header className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-semibold tracking-tight">Point of Sale</h1>
            <BranchScopeBadge
              activeBranchId={effectiveCompanyWide ? null : activeBranchId}
              activeBranchName={activeBranchName}
              fallbackLabel={
                canViewCompanyWide
                  ? "All Branches (Company-Wide)"
                  : "All Branches / No Branch Selected"
              }
            />
          </div>
          <p className="text-sm text-muted-foreground">
            Track live shift sales, peak hours, business-type floor or counter velocity, and CBMS compliance.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {offlinePendingCount > 0 && (
            <Button
              variant="outline"
              size="sm"
              disabled={!isOnline || isSyncing}
              onClick={() => void syncPendingTransactions()}
              className="gap-1.5 border-amber-500/40 bg-amber-500/10 text-amber-700 dark:text-amber-300"
            >
              <WifiOff className="size-3.5" />
              <span>Sync Offline ({offlinePendingCount})</span>
            </Button>
          )}
          <Button
            variant="outline"
            size="sm"
            onClick={handleRefreshAll}
            disabled={!branchReady || isRefreshing}
            className="gap-1.5"
          >
            <RefreshCw className={cn("size-3.5", isRefreshing && "animate-spin")} />
            <span>Refresh</span>
          </Button>
          <Button asChild size="sm">
            <Link href={isHospitality ? "/pos/restaurant" : "/pos/terminal"}>
              {isHospitality ? "Open restaurant terminal" : "Open terminal"}
              <ArrowRight className="ml-1 h-4 w-4" />
            </Link>
          </Button>
        </div>
      </header>

      <ScopeTabs
        tabs={MODE_TABS}
        value={mode}
        onValueChange={(next) => setMode(next as PosDashboardMode)}
        ariaLabel="POS dashboard view"
      />

      {!branchReady && (
        <BranchRequiredBanner description="Select an active branch from the header switcher to load branch-scoped POS analytics and shift telemetry." />
      )}

      {mode === "analytics" && (
        <div className="space-y-6">
          <PosAnalyticsFilters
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
            chartCurrency={chartCurrency}
            onCurrencyChange={setSelectedCurrency}
            businessTypeLabel={businessTypeBadge}
          />

          {invalidDateOrder && (
            <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 p-3 text-xs font-medium text-amber-800 dark:text-amber-300">
              Start date cannot be after end date. Adjust the period range to refresh POS analytics.
            </div>
          )}

          {branchReady && !hasPosAnalyticsRead ? (
            <div className="rounded-xl border border-border/80 bg-card p-6 text-center text-sm text-muted-foreground">
              POS transaction, session, or register view permission is required to display POS analytics.
            </div>
          ) : (
            <>
              {branchReady && trendsError && (
                <ReportErrorBanner
                  error={trendsErrorObj}
                  fallbackMessage="Could not load POS sales trends."
                  onRetry={() => void refetchTrends()}
                />
              )}

              <PosKpiGrid
                kpis={trendData?.kpis}
                authorized={trendData?.authorizedSections}
                currency={chartCurrency}
                isLoading={trendsLoading}
                branchReady={branchReady}
              />

              {branchReady && (
                <>
                  <SalesHourlyCharts
                    salesTrendSeries={trendData?.salesTrendSeries ?? []}
                    hourlyPeakSeries={trendData?.hourlyPeakSeries ?? []}
                    currency={chartCurrency}
                    authorized={trendData?.authorizedSections.transactions ?? false}
                    isLoading={trendsLoading}
                  />

                  {breakdownsError ? (
                    <ReportErrorBanner
                      error={breakdownsErrorObj}
                      fallbackMessage="Could not load POS product, register, and business-type breakdowns."
                      onRetry={() => void refetchBreakdowns()}
                    />
                  ) : (
                    <>
                      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
                        <TopItemsTaxCard
                          topItems={breakdownsData?.topItems ?? []}
                          taxAndCredit={breakdownsData?.taxAndCredit}
                          currency={chartCurrency}
                          authorized={
                            breakdownsData?.authorizedSections.transactions ?? false
                          }
                          isLoading={breakdownsLoading}
                        />
                        <RegisterCashierCard
                          registers={breakdownsData?.registers ?? []}
                          cashiers={breakdownsData?.cashiers ?? []}
                          branches={breakdownsData?.branches ?? []}
                          availableBranches={availableBranches}
                          companyWide={effectiveCompanyWide}
                          currency={chartCurrency}
                          authorized={
                            Boolean(
                              breakdownsData?.authorizedSections.registers ||
                                breakdownsData?.authorizedSections.transactions
                            )
                          }
                          isLoading={breakdownsLoading}
                        />
                      </div>

                      {hospitalityLensActive ? (
                        <HospitalityLensCard
                          hospitality={breakdownsData?.hospitality}
                          businessType={resolvedBusinessType}
                          currency={chartCurrency}
                          isLoading={breakdownsLoading}
                        />
                      ) : (
                        <CounterRetailLensCard
                          counterRetail={breakdownsData?.counterRetail}
                          businessType={resolvedBusinessType}
                          currency={chartCurrency}
                          isLoading={breakdownsLoading}
                        />
                      )}
                    </>
                  )}

                  {intelligenceError ? (
                    <ReportErrorBanner
                      error={intelligenceErrorObj}
                      fallbackMessage="Could not load POS run-rate forecast, shrinkage alerts, and stockout warnings."
                      onRetry={() => void refetchIntelligence()}
                    />
                  ) : (
                    <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
                      <PosForecastSeasonalityCard
                        forecast={intelligenceData?.forecast}
                        branchVelocities={intelligenceData?.branchVelocities ?? []}
                        availableBranches={availableBranches}
                        currency={
                          intelligenceData?.chartCurrency ?? chartCurrency
                        }
                        authorized={
                          intelligenceData?.authorizedSections.transactions ??
                          false
                        }
                        isLoading={intelligenceLoading}
                      />
                      <PosShrinkageStockoutCard
                        shrinkageAlerts={intelligenceData?.shrinkageAlerts ?? []}
                        stockoutRisks={intelligenceData?.stockoutRisks ?? []}
                        currency={
                          intelligenceData?.chartCurrency ?? chartCurrency
                        }
                        authorized={Boolean(
                          intelligenceData?.authorizedSections.transactions ||
                            intelligenceData?.authorizedSections.sessions
                        )}
                        isLoading={intelligenceLoading}
                      />
                    </div>
                  )}

                  {exceptionsError ? (
                    <ReportErrorBanner
                      error={exceptionsErrorObj}
                      fallbackMessage="Could not load POS operational exceptions."
                      onRetry={() => void refetchExceptions()}
                    />
                  ) : (
                    <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
                      <PaymentMixCard
                        paymentMix={trendData?.paymentMix ?? []}
                        currency={chartCurrency}
                        authorized={trendData?.authorizedSections.transactions ?? false}
                        isLoading={trendsLoading}
                      />
                      <div className="lg:col-span-2">
                        <PosExceptionsPanel
                          exceptions={exceptionsData}
                          currency={chartCurrency}
                          isLoading={exceptionsLoading}
                        />
                      </div>
                    </div>
                  )}
                </>
              )}
            </>
          )}
        </div>
      )}

      {mode === "operations" && (
        <div className="space-y-6">
          {/* Stat cards */}
          <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
            <div className="rounded-lg border bg-card p-4">
              <div className="flex items-center gap-2 text-muted-foreground">
                <Clock className="h-4 w-4" />
                <span className="text-xs font-medium">Open sessions</span>
              </div>
              <p className="mt-2 text-2xl font-bold">
                {sessionsLoading ? "—" : sessions.length}
              </p>
              <p className="text-xs text-muted-foreground">yours, currently open</p>
            </div>
            <div className="rounded-lg border bg-card p-4">
              <div className="flex items-center gap-2 text-muted-foreground">
                <UploadCloud className="h-4 w-4" />
                <span className="text-xs font-medium">CBMS pending</span>
              </div>
              <p className="mt-2 text-2xl font-bold">
                {cbmsLoading ? "—" : (cbms?.pendingTransactions ?? 0)}
              </p>
              <p className="text-xs text-muted-foreground">
                {cbms?.enabled ? "sync enabled" : "sync disabled"}
              </p>
            </div>
          </div>

          <div className="grid gap-4 lg:grid-cols-2">
            {/* Open sessions */}
            <section className="rounded-lg border bg-card p-4">
              <div className="mb-3 flex items-center justify-between">
                <h2 className="text-sm font-semibold">Your open sessions</h2>
                <Link
                  href="/pos/sessions"
                  className="text-xs text-muted-foreground hover:underline"
                >
                  View all
                </Link>
              </div>
              {sessionsLoading ? (
                <p className="text-sm text-muted-foreground">Loading…</p>
              ) : sessions.length === 0 ? (
                <p className="text-sm text-muted-foreground">
                  No open session. Open one from the terminal to start selling.
                </p>
              ) : (
                <ul className="space-y-2">
                  {sessions.map((session) => (
                    <li
                      key={session.id}
                      className="flex items-center justify-between gap-2 rounded-md border p-3"
                    >
                      <div>
                        <p className="text-sm font-medium">{session.registerName}</p>
                        <p className="text-xs text-muted-foreground">
                          Session {session.sessionNumber} · opened{" "}
                          {formatPosDateTime(session.openedAt)}
                        </p>
                      </div>
                      <p className="text-sm font-semibold">
                        {formatPosCurrency(session.grossSales)}
                      </p>
                    </li>
                  ))}
                </ul>
              )}
            </section>

            {/* Recent sales */}
            <section className="rounded-lg border bg-card p-4">
              <div className="mb-3 flex items-center justify-between">
                <h2 className="text-sm font-semibold">Recent sales</h2>
                <Link
                  href="/pos/transactions"
                  className="text-xs text-muted-foreground hover:underline"
                >
                  View all
                </Link>
              </div>
              {recentLoading ? (
                <p className="text-sm text-muted-foreground">Loading…</p>
              ) : sales.length === 0 ? (
                <p className="text-sm text-muted-foreground">No completed sales yet.</p>
              ) : (
                <ul className="space-y-2">
                  {sales.map((transaction) => (
                    <li
                      key={transaction.id}
                      className="flex items-center justify-between gap-2 rounded-md border p-3"
                    >
                      <div className="min-w-0">
                        <p className="truncate font-mono text-sm font-medium">
                          {transaction.transactionNumber}
                        </p>
                        <p className="text-xs text-muted-foreground">
                          {transaction.transactionDateNp} · {transaction.cashierName}
                        </p>
                      </div>
                      <p className="shrink-0 text-sm font-semibold">
                        {formatPosCurrency(transaction.totalAmount)}
                      </p>
                    </li>
                  ))}
                </ul>
              )}
            </section>
          </div>

          {/* Quick links */}
          <section>
            <h2 className="mb-3 text-sm font-semibold">Go to</h2>
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
              {dynamicQuickLinks.map(({ href, label, description, Icon }) => (
                <Link
                  key={href}
                  href={href}
                  className="rounded-lg border bg-card p-4 transition-colors hover:bg-accent"
                >
                  <Icon className="h-5 w-5 text-muted-foreground" />
                  <p className="mt-2 text-sm font-medium">{label}</p>
                  <p className="text-xs text-muted-foreground">{description}</p>
                </Link>
              ))}
            </div>
          </section>
        </div>
      )}
    </div>
  );
}
