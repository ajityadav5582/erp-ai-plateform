"use client";

import * as React from "react";
import { useSearchParams } from "next/navigation";
import {
  FileText,
  Archive,
  Package,
  TrendingUp,
  TrendingDown,
  Calendar,
  Layers,
} from "lucide-react";
import { useSelectedCompany, useSelectedFiscalYear } from "@/config/company-context";
import { useGetCompanyFiscalYearsQuery } from "@/services/company.service";
import { bsToAd, safeAdToBs } from "@/lib/nepali-date";
import { useGetStockCardQuery } from "@/services/stock.service";
import { useGetItemsQuery } from "@/services/item.service";
import { ReportPageHeader } from "@/components/reports/report-page-header";
import { ReportMetricCard } from "@/components/reports/report-metric-card";
import { ReportExportDropdown } from "@/components/reports/report-export-dropdown";
import { ReportViewToggle, type ReportViewMode } from "@/components/reports/report-view-toggle";
import { WarehouseFilter } from "@/components/stock/warehouse-filter";
import { Button } from "@/components/ui/button";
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

const TYPE_BADGES: Record<string, { label: string; className: string }> = {
  IN: { label: "IN", className: "bg-emerald-100 text-emerald-700 dark:bg-emerald-950 dark:text-emerald-400" },
  OUT: { label: "OUT", className: "bg-rose-100 text-rose-700 dark:bg-rose-950 dark:text-rose-400" },
  ADJUST: { label: "ADJUST", className: "bg-blue-100 text-blue-700 dark:bg-blue-950 dark:text-blue-400" },
  RESERVE: { label: "RESERVE", className: "bg-amber-100 text-amber-700 dark:bg-amber-950 dark:text-amber-400" },
  RELEASE: { label: "RELEASE", className: "bg-indigo-100 text-indigo-700 dark:bg-indigo-950 dark:text-indigo-400" },
};

function StockLedgerContent() {
  const searchParams = useSearchParams();
  const paramItemId = searchParams.get("itemId");
  const paramWarehouseId = searchParams.get("warehouseId");
  const paramFrom = searchParams.get("from");
  const paramTo = searchParams.get("to");

  const today = React.useMemo(() => new Date(), []);
  const defaultFrom = React.useMemo(() => {
    if (paramFrom) return paramFrom;
    const d = new Date(today.getFullYear(), today.getMonth(), 1);
    return formatYMD(d);
  }, [paramFrom, today]);
  const defaultTo = React.useMemo(() => paramTo || formatYMD(today), [paramTo, today]);

  const [itemId, setItemId] = React.useState<number | "">(paramItemId ? Number(paramItemId) : "");
  const [warehouseId, setWarehouseId] = React.useState<number | "">(
    paramWarehouseId ? Number(paramWarehouseId) : ""
  );
  const [from, setFrom] = React.useState<string>(defaultFrom);
  const [to, setTo] = React.useState<string>(defaultTo);
  const [typeFilter, setTypeFilter] = React.useState<string>("");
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

  // Fetch items list for selector
  const { data: itemsPage, isLoading: isItemsLoading } = useGetItemsQuery({
    size: 200,
    sort: "nameEn,asc",
  });
  const items = itemsPage?.content ?? [];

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

  const { data, isLoading, isFetching, isError, refetch } = useGetStockCardQuery(
    {
      itemId: Number(itemId),
      from: isoFrom || new Date(0).toISOString(),
      to: isoTo || new Date().toISOString(),
      warehouseId: warehouseId || undefined,
      type: typeFilter || undefined,
    },
    { skip: !itemId || !isoFrom || !isoTo }
  );

  const rows = data?.rows ?? [];
  const netDelta = (data?.closingBalance ?? 0) - (data?.openingBalance ?? 0);

  // Export handlers
  const handleExportCsv = () => {
    if (rows.length === 0) return;
    const headers = [
      "Movement Date",
      "Movement Type",
      "Reference Type",
      "Reference Number",
      "Warehouse",
      "Quantity",
      "Net Delta",
      "Running Balance",
      "Posted By",
      "Notes",
    ];
    const csvContent = [
      headers.join(","),
      ...rows.map((r) =>
        [
          `"${new Date(r.movementDate).toLocaleString()}"`,
          `"${r.movementType}"`,
          `"${r.referenceType ?? ""}"`,
          `"${r.referenceNumber ?? ""}"`,
          `"${r.warehouseName} (${r.warehouseCode})"`,
          r.quantity,
          r.onHandDelta,
          r.runningBalance,
          `"${r.postedBy ?? ""}"`,
          `"${(r.notes ?? "").replace(/"/g, '""')}"`,
        ].join(",")
      ),
    ].join("\n");

    const blob = new Blob([csvContent], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `stock-ledger-item-${itemId}-${from}-to-${to}.csv`;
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

  const selectedItem = items.find((it) => it.id === Number(itemId));

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      {/* Header */}
      <ReportPageHeader
        title="Stock Card (Ledger)"
        subtitleNp="स्टक कार्ड खाता"
        description="Chronological stock movement transactions, running inventory balances, and source audit references for a specific item."
        badgeText={selectedItem ? `${selectedItem.sku}` : "Stock Card"}
        badgeVariant="secondary"
        icon={FileText}
        backHref="/stock/summary"
        backLabel="Back to Stock Summary"
        onRefresh={() => refetch()}
        isRefreshing={isFetching}
        actions={
          <div className="flex items-center gap-2">
            <ReportViewToggle
              value={viewMode}
              onChange={setViewMode}
              rowCount={rows.length}
            />
            <ReportExportDropdown
              onExportCsv={handleExportCsv}
              onPrint={handlePrint}
              onCopyData={handleCopyJson}
              disabled={isLoading || rows.length === 0}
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
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3.5 pt-1">
          <div className="space-y-1.5 lg:col-span-2">
            <label className="text-xs sm:text-sm font-medium text-muted-foreground">Select Item *</label>
            <select
              className="w-full h-10 rounded-lg border border-input bg-background px-3 text-sm shadow-2xs focus-visible:outline-hidden focus-visible:ring-1 focus-visible:ring-ring"
              value={itemId}
              onChange={(e) => setItemId(e.target.value ? Number(e.target.value) : "")}
              disabled={isItemsLoading}
            >
              <option value="">Choose item to view stock card…</option>
              {items.map((it) => (
                <option key={it.id} value={it.id}>
                  {it.sku} — {it.nameEn}
                </option>
              ))}
            </select>
          </div>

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
        </div>

        <div className="pt-1 flex items-center gap-3">
          <label className="text-xs sm:text-sm font-medium text-muted-foreground shrink-0">Movement Type:</label>
          <select
            className="h-9 w-60 rounded-lg border border-input bg-background px-3 text-xs sm:text-sm shadow-2xs focus-visible:outline-hidden focus-visible:ring-1 focus-visible:ring-ring"
            value={typeFilter}
            onChange={(e) => setTypeFilter(e.target.value)}
          >
            <option value="">All Movement Types</option>
            <option value="IN">IN (Receipts)</option>
            <option value="OUT">OUT (Issues / Sales)</option>
            <option value="ADJUST">ADJUST (Reconciliation)</option>
            <option value="RESERVE">RESERVE</option>
            <option value="RELEASE">RELEASE</option>
          </select>
        </div>
      </div>

      {/* KPI Metric Cards */}
      {itemId && data && (
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3.5 sm:gap-4">
          <ReportMetricCard
            title="Opening Balance"
            value={fmt(data.openingBalance)}
            subtitle="Starting period quantity"
            icon={Archive}
            variant="default"
          />
          <ReportMetricCard
            title="Movements Logged"
            value={rows.length}
            subtitle="Total transactions in period"
            icon={Layers}
            variant="purple"
          />
          <ReportMetricCard
            title="Net Period Change"
            value={`${netDelta >= 0 ? "+" : ""}${fmt(netDelta)}`}
            subtitle="Closing minus opening"
            icon={netDelta >= 0 ? TrendingUp : TrendingDown}
            variant={netDelta >= 0 ? "success" : "warning"}
          />
          <ReportMetricCard
            title="Closing Balance"
            value={fmt(data.closingBalance)}
            subtitle="Ending running on-hand"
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
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider">Date & Time</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider">Type</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider">Reference / Order #</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider">Warehouse</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider">Batch / Expiry</TableHead>
                  <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider">Quantity</TableHead>
                  <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider">On-Hand Δ</TableHead>
                  <TableHead className="text-right font-semibold text-primary text-xs uppercase tracking-wider">Running Balance</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider">User / Note</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {isLoading ? (
                  <TableSkeletonRows columns={9} />
                ) : isError ? (
                  <TableErrorRow
                    columns={9}
                    title="Could not load stock card ledger"
                    description="The stock card inquiry did not complete. Check your connection and try again."
                    onRetry={refetch}
                  />
                ) : !itemId ? (
                  <TableRow>
                    <TableCell colSpan={9} className="h-60 text-center">
                      <div className="flex flex-col items-center justify-center gap-2 max-w-sm mx-auto p-4">
                        <div className="flex size-12 items-center justify-center rounded-full bg-muted">
                          <FileText className="size-6 text-muted-foreground" />
                        </div>
                        <p className="text-base font-semibold text-foreground">Select an Item</p>
                        <p className="text-xs text-muted-foreground">
                          Please choose an item from the dropdown selector above to inspect its stock card ledger.
                        </p>
                      </div>
                    </TableCell>
                  </TableRow>
                ) : rows.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={9} className="h-60 text-center">
                      <div className="flex flex-col items-center justify-center gap-2 max-w-sm mx-auto p-4">
                        <div className="flex size-12 items-center justify-center rounded-full bg-muted">
                          <Layers className="size-6 text-muted-foreground" />
                        </div>
                        <p className="text-base font-semibold text-foreground">No movements recorded</p>
                        <p className="text-xs text-muted-foreground">
                          No transactions found for this item between {from} and {to}.
                        </p>
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => setPreset("all-time")}
                          className="mt-2 text-xs"
                        >
                          View Inception History
                        </Button>
                      </div>
                    </TableCell>
                  </TableRow>
                ) : (
                  rows.map((r, i) => {
                    const badge = TYPE_BADGES[r.movementType] ?? {
                      label: r.movementType,
                      className: "bg-muted text-muted-foreground",
                    };
                    return (
                      <TableRow
                        key={`${r.movementDate}-${i}`}
                        className="transition-colors hover:bg-muted/50"
                      >
                        <TableCell className="text-muted-foreground whitespace-nowrap py-3.5 px-4 text-sm">
                          {new Date(r.movementDate).toLocaleString()}
                        </TableCell>
                        <TableCell className="py-3.5 px-4">
                          <span
                            className={`inline-block px-2.5 py-0.5 rounded text-xs font-semibold tracking-wide ${badge.className}`}
                          >
                            {badge.label}
                          </span>
                        </TableCell>
                        <TableCell className="font-mono text-muted-foreground py-3.5 px-4 text-sm">
                          {r.referenceNumber ? (
                            <span className="font-semibold text-foreground">{r.referenceNumber}</span>
                          ) : (
                            r.referenceType ?? "—"
                          )}
                        </TableCell>
                        <TableCell className="text-muted-foreground py-3.5 px-4 text-sm">
                          {r.warehouseName}{" "}
                          <span className="text-xs font-mono text-muted-foreground/80">
                            ({r.warehouseCode})
                          </span>
                        </TableCell>
                        <TableCell className="py-3.5 px-4 text-xs font-mono text-muted-foreground whitespace-nowrap">
                          {r.batchNumber || r.expiryDate ? (
                            <div className="space-y-0.5">
                              {r.batchNumber && <div className="text-foreground">{r.batchNumber}</div>}
                              {r.expiryDate && <div>Exp: {r.expiryDate}</div>}
                            </div>
                          ) : (
                            "—"
                          )}
                        </TableCell>
                        <TableCell className="text-right font-mono font-semibold text-foreground py-3.5 px-4 text-sm">
                          {fmt(r.quantity)}
                          {Number(r.freeQty ?? 0) > 0 && (
                            <span className="block text-[11px] font-medium text-emerald-600 dark:text-emerald-400">
                              (incl. {fmt(r.freeQty)} free)
                            </span>
                          )}
                        </TableCell>
                        <TableCell
                          className={`text-right font-mono font-semibold py-3.5 px-4 text-sm ${
                            r.onHandDelta > 0
                              ? "text-emerald-600 dark:text-emerald-400"
                              : r.onHandDelta < 0
                              ? "text-rose-600 dark:text-rose-400"
                              : "text-muted-foreground"
                          }`}
                        >
                          {r.onHandDelta > 0 ? `+${fmt(r.onHandDelta)}` : fmt(r.onHandDelta)}
                        </TableCell>
                        <TableCell className="text-right font-mono font-bold text-foreground py-3.5 px-4 text-sm">
                          {fmt(r.runningBalance)}
                        </TableCell>
                        <TableCell className="text-muted-foreground max-w-xs truncate text-xs py-3.5 px-4">
                          {r.notes || (r.postedBy ? `By: ${r.postedBy}` : "—")}
                        </TableCell>
                      </TableRow>
                    );
                  })
                )}
              </TableBody>
            </Table>
          </div>
        </div>
      ) : (
        /* Content: Touch-Friendly Card View (Mobile & Tablet) */
        <div className="space-y-3">
          {isLoading ? (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {[1, 2, 3, 4].map((n) => (
                <Card key={n} className="h-36 animate-pulse bg-muted/40" />
              ))}
            </div>
          ) : !itemId ? (
            <div className="rounded-xl border border-border/80 bg-card p-8 text-center text-muted-foreground">
              Please choose an item above to inspect its stock ledger.
            </div>
          ) : rows.length === 0 ? (
            <div className="rounded-xl border border-border/80 bg-card p-8 text-center text-muted-foreground">
              No transactions found for this item in this period.
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {rows.map((r, i) => {
                const badge = TYPE_BADGES[r.movementType] ?? {
                  label: r.movementType,
                  className: "bg-muted text-muted-foreground",
                };
                return (
                  <Card key={`${r.movementDate}-${i}`} className="shadow-2xs">
                    <CardContent className="p-4 space-y-2">
                      <div className="flex items-start justify-between gap-2">
                        <div>
                          <span
                            className={`inline-block px-2 py-0.5 rounded text-[10px] font-semibold tracking-wide ${badge.className}`}
                          >
                            {badge.label}
                          </span>
                          <span className="text-xs text-muted-foreground ml-2">
                            {new Date(r.movementDate).toLocaleString()}
                          </span>
                        </div>
                        <span className="font-mono text-xs font-bold text-primary">
                          Bal: {fmt(r.runningBalance)}
                        </span>
                      </div>

                      <div className="flex items-center justify-between text-xs pt-1 border-t border-border/60">
                        <span className="text-muted-foreground">
                          Ref: {r.referenceNumber ?? r.referenceType ?? "—"}
                        </span>
                        <span className="font-mono font-semibold text-foreground">
                          Qty: {fmt(r.quantity)}
                          {Number(r.freeQty ?? 0) > 0 ? ` (${fmt(r.freeQty)} free)` : ""}{" "}
                          ({r.onHandDelta > 0 ? `+${fmt(r.onHandDelta)}` : fmt(r.onHandDelta)})
                        </span>
                      </div>
                      {(r.batchNumber || r.expiryDate) && (
                        <div className="text-[11px] font-mono text-muted-foreground">
                          {r.batchNumber ? `Batch: ${r.batchNumber}` : ""}
                          {r.batchNumber && r.expiryDate ? " · " : ""}
                          {r.expiryDate ? `Exp: ${r.expiryDate}` : ""}
                        </div>
                      )}

                      <div className="text-[11px] text-muted-foreground flex justify-between">
                        <span>{r.warehouseName}</span>
                        <span>{r.notes || (r.postedBy ? `By: ${r.postedBy}` : "")}</span>
                      </div>
                    </CardContent>
                  </Card>
                );
              })}
            </div>
          )}
        </div>
      )}
    </div>
  );
}

export default function StockLedgerPage() {
  return (
    <React.Suspense
      fallback={
        <div className="p-6 max-w-7xl mx-auto space-y-4">
          <div className="h-10 w-48 bg-muted animate-pulse rounded" />
          <div className="h-64 w-full bg-muted animate-pulse rounded-xl" />
        </div>
      }
    >
      <StockLedgerContent />
    </React.Suspense>
  );
}
