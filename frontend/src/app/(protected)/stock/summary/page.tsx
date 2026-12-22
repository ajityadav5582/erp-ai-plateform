"use client";

import * as React from "react";
import Link from "next/link";
import {
  Activity,
  Archive,
  TrendingUp,
  TrendingDown,
  Scale,
  Package,
  Search,
  ExternalLink,
  Calendar,
  Layers,
  ArrowRight,
} from "lucide-react";
import { useSelectedCompany, useSelectedFiscalYear } from "@/config/company-context";
import { useGetCompanyFiscalYearsQuery } from "@/services/company.service";
import { bsToAd, safeAdToBs } from "@/lib/nepali-date";
import { useGetStockMovementSummaryQuery } from "@/services/stock.service";
import { ReportPageHeader } from "@/components/reports/report-page-header";
import { ReportMetricCard } from "@/components/reports/report-metric-card";
import { ReportExportDropdown } from "@/components/reports/report-export-dropdown";
import { ReportViewToggle, type ReportViewMode } from "@/components/reports/report-view-toggle";
import { WarehouseFilter } from "@/components/stock/warehouse-filter";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent } from "@/components/ui/card";
import { TableSkeletonRows, TableErrorRow } from "@/components/common/table-state";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";

const fmt = (n: number | null | undefined) => (n ?? 0).toLocaleString();

function formatYMD(date: Date): string {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

export default function StockSummaryPage() {
  const today = React.useMemo(() => new Date(), []);
  const defaultFrom = React.useMemo(() => {
    const d = new Date(today.getFullYear(), today.getMonth(), 1);
    return formatYMD(d);
  }, [today]);
  const defaultTo = React.useMemo(() => formatYMD(today), [today]);

  const [from, setFrom] = React.useState<string>(defaultFrom);
  const [to, setTo] = React.useState<string>(defaultTo);
  const [warehouseId, setWarehouseId] = React.useState<number | "">("");
  const [searchQuery, setSearchQuery] = React.useState("");
  const [viewMode, setViewMode] = React.useState<ReportViewMode>("table");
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

  // Date Presets
  const setPreset = (preset: "this-month" | "last-30" | "this-year" | "fy" | "all-time") => {
    const now = new Date();
    let toStr = formatYMD(now);
    let fromStr = toStr;

    if (preset === "this-month") {
      fromStr = formatYMD(new Date(now.getFullYear(), now.getMonth(), 1));
    } else if (preset === "last-30") {
      const past = new Date(now);
      past.setDate(past.getDate() - 30);
      fromStr = formatYMD(past);
    } else if (preset === "this-year") {
      fromStr = formatYMD(new Date(now.getFullYear(), 0, 1));
    } else if (preset === "fy") {
      if (activeFiscalYear?.startDateAd) {
        fromStr = activeFiscalYear.startDateAd;
        if (activeFiscalYear.endDateAd && toStr > activeFiscalYear.endDateAd) {
          toStr = activeFiscalYear.endDateAd;
        }
      } else {
        const bsToday = safeAdToBs(toStr);
        if (bsToday) {
          const fyStartYear = bsToday.month >= 4 ? bsToday.year : bsToday.year - 1;
          fromStr = bsToAd(fyStartYear, 4, 1);
        }
      }
    } else if (preset === "all-time") {
      fromStr = "2020-01-01";
    }

    setFrom(fromStr);
    setTo(toStr);
  };

  // Safe ISO dates
  const isoFrom = React.useMemo(() => {
    if (!from || isNaN(new Date(from).getTime())) return undefined;
    return new Date(`${from}T00:00:00.000Z`).toISOString();
  }, [from]);

  const isoTo = React.useMemo(() => {
    if (!to || isNaN(new Date(to).getTime())) return undefined;
    return new Date(`${to}T23:59:59.999Z`).toISOString();
  }, [to]);

  const { data, isLoading, isFetching, isError, refetch } = useGetStockMovementSummaryQuery(
    {
      from: isoFrom || new Date(0).toISOString(),
      to: isoTo || new Date().toISOString(),
      warehouseId: warehouseId || undefined,
    },
    { skip: !isoFrom || !isoTo }
  );

  const allRows = React.useMemo(() => data?.rows ?? [], [data?.rows]);

  // Filter rows locally by search query
  const filteredRows = React.useMemo(() => {
    if (!searchQuery.trim()) return allRows;
    const q = searchQuery.toLowerCase();
    return allRows.filter(
      (r) =>
        r.sku?.toLowerCase().includes(q) ||
        r.itemName?.toLowerCase().includes(q) ||
        r.warehouseName?.toLowerCase().includes(q) ||
        r.warehouseCode?.toLowerCase().includes(q) ||
        r.unitCode?.toLowerCase().includes(q)
    );
  }, [allRows, searchQuery]);

  // Export handlers
  const handleExportCsv = () => {
    if (filteredRows.length === 0) return;
    const headers = [
      "Item SKU",
      "Item Name",
      "Warehouse",
      "Warehouse Code",
      "Unit",
      "Opening Qty",
      "Stock In",
      "Stock Out",
      "Adjustments",
      "Closing Qty",
    ];
    const csvContent = [
      headers.join(","),
      ...filteredRows.map((r) =>
        [
          `"${r.sku ?? ""}"`,
          `"${(r.itemName ?? "").replace(/"/g, '""')}"`,
          `"${r.warehouseName ?? ""}"`,
          `"${r.warehouseCode ?? ""}"`,
          `"${r.unitCode ?? ""}"`,
          r.opening,
          r.totalIn,
          r.totalOut,
          r.totalAdjust,
          r.closing,
        ].join(",")
      ),
    ].join("\n");

    const blob = new Blob([csvContent], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `stock-movement-summary-${from}-to-${to}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handlePrint = () => {
    window.print();
  };

  const handleCopyJson = () => {
    if (!data) return;
    navigator.clipboard.writeText(JSON.stringify(data, null, 2));
  };

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      {/* Header */}
      <ReportPageHeader
        title="Stock Movement Summary"
        subtitleNp="स्टक चालचलन सारांश"
        description="Period movement reconciliation: opening balance, receipts (in), issues (out), adjustments, and closing stock per item across warehouses."
        badgeText="Period Audit"
        badgeVariant="secondary"
        icon={Activity}
        backHref="/reports"
        backLabel="Back to Reports"
        onRefresh={() => refetch()}
        isRefreshing={isFetching}
        actions={
          <div className="flex items-center gap-2">
            <ReportViewToggle
              value={viewMode}
              onChange={setViewMode}
              rowCount={filteredRows.length}
            />
            <ReportExportDropdown
              onExportCsv={handleExportCsv}
              onPrint={handlePrint}
              onCopyData={handleCopyJson}
              disabled={isLoading || filteredRows.length === 0}
            />
          </div>
        }
      />

      {/* Filter and Date Presets Bar */}
      <div className="space-y-4 rounded-xl border border-border bg-card p-4 sm:p-5 shadow-xs">
        {/* Presets Row */}
        <div className="flex flex-wrap items-center gap-2">
          <span className="text-xs sm:text-sm font-semibold text-muted-foreground mr-1 flex items-center gap-1.5">
            <Calendar className="size-4" /> Presets:
          </span>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => setPreset("this-month")}
            className="h-8 text-xs sm:text-sm px-3 rounded-lg"
          >
            This Month
          </Button>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => setPreset("last-30")}
            className="h-8 text-xs sm:text-sm px-3 rounded-lg"
          >
            Last 30 Days
          </Button>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => setPreset("this-year")}
            className="h-8 text-xs sm:text-sm px-3 rounded-lg"
          >
            This Year
          </Button>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => setPreset("fy")}
            className="h-8 text-xs sm:text-sm px-3 rounded-lg"
          >
            Fiscal Year (FY)
          </Button>
          <Button
            type="button"
            variant="secondary"
            size="sm"
            onClick={() => setPreset("all-time")}
            className="h-8 text-xs sm:text-sm px-3 rounded-lg font-medium"
          >
            All Time (Inception)
          </Button>
        </div>

        {/* Inputs Filter Row */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3.5 pt-1">
          <div className="space-y-1.5">
            <label className="text-xs sm:text-sm font-medium text-muted-foreground">From Date</label>
            <input
              type="date"
              className="w-full h-10 rounded-lg border border-input bg-background px-3 text-sm shadow-2xs focus-visible:outline-hidden focus-visible:ring-1 focus-visible:ring-ring"
              value={from}
              onChange={(e) => setFrom(e.target.value)}
            />
          </div>

          <div className="space-y-1.5">
            <label className="text-xs sm:text-sm font-medium text-muted-foreground">To Date</label>
            <input
              type="date"
              className="w-full h-10 rounded-lg border border-input bg-background px-3 text-sm shadow-2xs focus-visible:outline-hidden focus-visible:ring-1 focus-visible:ring-ring"
              value={to}
              onChange={(e) => setTo(e.target.value)}
            />
          </div>

          <div className="space-y-1.5">
            <label className="text-xs sm:text-sm font-medium text-muted-foreground">Warehouse</label>
            <WarehouseFilter
              value={warehouseId}
              onChange={(v) => setWarehouseId(v)}
            />
          </div>

          <div className="space-y-1.5">
            <label className="text-xs sm:text-sm font-medium text-muted-foreground">Search Items</label>
            <div className="relative">
              <Search className="absolute left-3 top-1/2 -translate-y-1/2 size-4 text-muted-foreground" />
              <Input
                type="search"
                placeholder="Filter by SKU or name…"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                className="h-10 pl-9 text-sm rounded-lg shadow-2xs"
              />
            </div>
          </div>
        </div>
      </div>

      {/* KPI Metric Cards */}
      {data && (
        <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-5 gap-3 sm:gap-4">
          <ReportMetricCard
            title="Total Opening"
            value={fmt(data.totalOpening)}
            subtitle="Starting period on-hand"
            icon={Archive}
            variant="default"
          />
          <ReportMetricCard
            title="Total In"
            value={fmt(data.totalIn)}
            subtitle="Receipts, purchases, returns"
            icon={TrendingUp}
            variant="success"
          />
          <ReportMetricCard
            title="Total Out"
            value={fmt(data.totalOut)}
            subtitle="Sales, dispatches, issues"
            icon={TrendingDown}
            variant="warning"
          />
          <ReportMetricCard
            title="Total Adjust"
            value={fmt(data.totalAdjust)}
            subtitle="Stock count reconciliations"
            icon={Scale}
            variant="purple"
          />
          <ReportMetricCard
            title="Total Closing"
            value={fmt(data.totalClosing)}
            subtitle="Ending period balance"
            icon={Package}
            variant="primary"
          />
        </div>
      )}

      {/* Content: Table View */}
      {viewMode === "table" ? (
        <div className="rounded-xl border border-border bg-card shadow-sm overflow-hidden">
          <div className="overflow-x-auto">
            <Table className="min-w-[850px] text-sm">
              <TableHeader className="bg-muted/40">
                <TableRow className="h-11">
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider">Item Master</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider">Warehouse</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider">UOM</TableHead>
                  <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider">Opening</TableHead>
                  <TableHead className="text-right font-semibold text-emerald-600 dark:text-emerald-400 text-xs uppercase tracking-wider">
                    Stock In
                  </TableHead>
                  <TableHead className="text-right font-semibold text-rose-600 dark:text-rose-400 text-xs uppercase tracking-wider">
                    Stock Out
                  </TableHead>
                  <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider">Adjust</TableHead>
                  <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider">Closing</TableHead>
                  <TableHead className="w-12 text-center font-semibold text-foreground text-xs uppercase tracking-wider">Ledger</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {isLoading ? (
                  <TableSkeletonRows columns={9} />
                ) : isError ? (
                  <TableErrorRow
                    columns={9}
                    title="Could not load the movement summary"
                    description="The stock movement summary did not complete. Check your connection and try again."
                    onRetry={refetch}
                  />
                ) : filteredRows.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={9} className="h-64 text-center">
                      <div className="flex flex-col items-center justify-center gap-2 max-w-sm mx-auto p-4">
                        <div className="flex size-12 items-center justify-center rounded-full bg-muted">
                          <Layers className="size-6 text-muted-foreground" />
                        </div>
                        <p className="text-base font-semibold text-foreground">No movements found</p>
                        <p className="text-sm text-muted-foreground">
                          {searchQuery
                            ? `No records matching "${searchQuery}".`
                            : `No stock movements were registered between ${from} and ${to}. Try expanding the date range.`}
                        </p>
                        {!searchQuery && (
                          <Button
                            variant="outline"
                            size="sm"
                            onClick={() => setPreset("all-time")}
                            className="mt-2 text-sm"
                          >
                            View All Time Movements
                          </Button>
                        )}
                      </div>
                    </TableCell>
                  </TableRow>
                ) : (
                  filteredRows.map((r, i) => (
                    <TableRow
                      key={`${r.itemId}-${r.warehouseId}-${r.unitId}-${i}`}
                      className="transition-colors hover:bg-muted/50"
                    >
                      <TableCell className="font-medium text-foreground py-3.5 px-4">
                        <div className="flex flex-col">
                          <span className="font-semibold text-sm">{r.itemName ?? `#${r.itemId}`}</span>
                          <span className="font-mono text-xs text-muted-foreground">
                            {r.sku ?? "No SKU"}
                          </span>
                        </div>
                      </TableCell>
                      <TableCell className="text-muted-foreground py-3.5 px-4">
                        <div className="flex flex-col">
                          <span className="font-medium text-foreground">{r.warehouseName}</span>
                          <span className="text-xs text-muted-foreground font-mono">
                            {r.warehouseCode}
                          </span>
                        </div>
                      </TableCell>
                      <TableCell className="text-muted-foreground py-3.5 px-4">
                        <Badge variant="outline" className="text-xs font-normal px-2 py-0.5">
                          {r.unitCode}
                        </Badge>
                      </TableCell>
                      <TableCell className="text-right text-muted-foreground font-mono text-sm py-3.5 px-4">
                        {fmt(r.opening)}
                      </TableCell>
                      <TableCell className="text-right text-emerald-600 dark:text-emerald-400 font-semibold font-mono text-sm py-3.5 px-4">
                        {r.totalIn > 0 ? `+${fmt(r.totalIn)}` : fmt(r.totalIn)}
                      </TableCell>
                      <TableCell className="text-right text-rose-600 dark:text-rose-400 font-semibold font-mono text-sm py-3.5 px-4">
                        {r.totalOut > 0 ? `-${fmt(r.totalOut)}` : fmt(r.totalOut)}
                      </TableCell>
                      <TableCell className="text-right text-muted-foreground font-mono text-sm py-3.5 px-4">
                        {r.totalAdjust > 0 ? `+${fmt(r.totalAdjust)}` : fmt(r.totalAdjust)}
                      </TableCell>
                      <TableCell className="text-right font-bold text-foreground font-mono text-sm py-3.5 px-4">
                        {fmt(r.closing)}
                      </TableCell>
                      <TableCell className="text-center py-3.5 px-4">
                        <Link
                          href={`/stock/ledger?itemId=${r.itemId}&warehouseId=${r.warehouseId}&from=${from}&to=${to}`}
                          className="inline-flex size-8 items-center justify-center rounded-lg text-muted-foreground hover:bg-muted hover:text-foreground transition-colors"
                          title="View Item Stock Card Ledger"
                        >
                          <ExternalLink className="size-4" />
                        </Link>
                      </TableCell>
                    </TableRow>
                  ))
                )}
              </TableBody>
              {/* Sticky Summary Footer */}
              {data && filteredRows.length > 0 && (
                <tfoot className="border-t-2 border-border bg-muted/40 font-semibold text-sm">
                  <TableRow className="h-12">
                    <TableCell colSpan={3} className="text-foreground font-bold px-4">
                      Grand Totals ({filteredRows.length} items)
                    </TableCell>
                    <TableCell className="text-right font-mono text-foreground px-4">
                      {fmt(data.totalOpening)}
                    </TableCell>
                    <TableCell className="text-right font-mono text-emerald-600 dark:text-emerald-400 px-4">
                      +{fmt(data.totalIn)}
                    </TableCell>
                    <TableCell className="text-right font-mono text-rose-600 dark:text-rose-400 px-4">
                      -{fmt(data.totalOut)}
                    </TableCell>
                    <TableCell className="text-right font-mono text-foreground px-4">
                      {fmt(data.totalAdjust)}
                    </TableCell>
                    <TableCell className="text-right font-mono font-bold text-primary px-4">
                      {fmt(data.totalClosing)}
                    </TableCell>
                    <TableCell />
                  </TableRow>
                </tfoot>
              )}
            </Table>
          </div>
        </div>
      ) : (
        /* Content: Touch-Friendly Card View (Mobile & Tablet) */
        <div className="space-y-3">
          {isLoading ? (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {[1, 2, 3, 4].map((n) => (
                <Card key={n} className="h-44 animate-pulse bg-muted/40" />
              ))}
            </div>
          ) : filteredRows.length === 0 ? (
            <div className="rounded-xl border border-border/80 bg-card p-8 text-center text-muted-foreground">
              No stock movements found in this period.
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {filteredRows.map((r, i) => (
                <Card
                  key={`${r.itemId}-${r.warehouseId}-${r.unitId}-${i}`}
                  className="shadow-2xs hover:shadow-xs transition-shadow"
                >
                  <CardContent className="p-4 space-y-3">
                    <div className="flex items-start justify-between gap-2">
                      <div>
                        <h3 className="font-semibold text-foreground text-sm leading-tight">
                          {r.itemName ?? `#${r.itemId}`}
                        </h3>
                        <p className="font-mono text-xs text-muted-foreground mt-0.5">
                          {r.sku ?? "No SKU"}
                        </p>
                      </div>
                      <div className="flex items-center gap-1.5 shrink-0">
                        <Badge variant="outline" className="text-[10px] font-normal">
                          {r.unitCode}
                        </Badge>
                        <Badge variant="secondary" className="text-[10px]">
                          {r.warehouseCode}
                        </Badge>
                      </div>
                    </div>

                    <div className="grid grid-cols-4 gap-2 pt-2 border-t border-border/60 text-center">
                      <div>
                        <span className="text-[10px] text-muted-foreground block">Opening</span>
                        <span className="font-mono text-xs font-medium text-foreground">
                          {fmt(r.opening)}
                        </span>
                      </div>
                      <div>
                        <span className="text-[10px] text-emerald-600 dark:text-emerald-400 block">In</span>
                        <span className="font-mono text-xs font-semibold text-emerald-600 dark:text-emerald-400">
                          {r.totalIn > 0 ? `+${fmt(r.totalIn)}` : fmt(r.totalIn)}
                        </span>
                      </div>
                      <div>
                        <span className="text-[10px] text-rose-600 dark:text-rose-400 block">Out</span>
                        <span className="font-mono text-xs font-semibold text-rose-600 dark:text-rose-400">
                          {r.totalOut > 0 ? `-${fmt(r.totalOut)}` : fmt(r.totalOut)}
                        </span>
                      </div>
                      <div>
                        <span className="text-[10px] text-primary block">Closing</span>
                        <span className="font-mono text-xs font-bold text-primary">
                          {fmt(r.closing)}
                        </span>
                      </div>
                    </div>

                    <div className="pt-2 border-t border-border/60 flex items-center justify-between text-xs text-muted-foreground">
                      <span>Warehouse: {r.warehouseName}</span>
                      <Link
                        href={`/stock/ledger?itemId=${r.itemId}&warehouseId=${r.warehouseId}&from=${from}&to=${to}`}
                        className="inline-flex items-center gap-1 text-primary hover:underline font-medium"
                      >
                        Ledger <ArrowRight className="size-3" />
                      </Link>
                    </div>
                  </CardContent>
                </Card>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
