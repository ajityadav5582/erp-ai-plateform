"use client";

import { useState } from "react";
import Link from "next/link";
import { Clock, RefreshCw, ChevronLeft, ChevronRight, ArrowLeft } from "lucide-react";
import {
  useGetStockAgingQuery,
  type StockAgingRow,
} from "@/services/stock.service";
import { Button } from "@/components/ui/button";
import { TableSkeletonRows, TableErrorRow } from "@/components/common/table-state";
import { WarehouseFilter } from "@/components/stock/warehouse-filter";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";

const BUCKET_LABEL: Record<StockAgingRow["ageBucket"], string> = {
  NEVER_MOVED: "Never moved",
  FRESH: "0–30 days",
  AGING: "31–90 days",
  SLOW: "91–180 days",
  STAGNANT: "181–365 days",
  DEAD: "Over a year",
};

const BUCKET_CLASS: Record<StockAgingRow["ageBucket"], string> = {
  NEVER_MOVED: "bg-slate-100 text-slate-700 dark:bg-slate-800 dark:text-slate-300",
  FRESH: "bg-emerald-100 text-emerald-700 dark:bg-emerald-950 dark:text-emerald-400",
  AGING: "bg-blue-100 text-blue-700 dark:bg-blue-950 dark:text-blue-400",
  SLOW: "bg-amber-100 text-amber-700 dark:bg-amber-950 dark:text-amber-400",
  STAGNANT: "bg-orange-100 text-orange-700 dark:bg-orange-950 dark:text-orange-400",
  DEAD: "bg-red-100 text-red-700 dark:bg-red-950 dark:text-red-400",
};

const money = (n: number | null | undefined) =>
  (n ?? 0).toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 });

const qty = (n: number | null | undefined) => (n ?? 0).toLocaleString();

export default function StockAgingPage() {
  const [page, setPage] = useState(0);
  const [pageSize] = useState(20);
  const [minDays, setMinDays] = useState(0);
  const [warehouseId, setWarehouseId] = useState<number | "">("");

  const { data, isLoading, isFetching, isError, refetch } = useGetStockAgingQuery({
    page,
    size: pageSize,
    minDays,
    warehouseId: warehouseId || undefined,
  });

  const rows = data?.content ?? [];
  const totalElements = data?.totalElements ?? 0;
  const totalPages = data?.totalPages ?? 0;

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <Link
            href="/reports"
            className="inline-flex items-center gap-1.5 text-xs font-medium text-muted-foreground hover:text-foreground transition-colors group mb-2"
          >
            <ArrowLeft className="size-3.5 transition-transform group-hover:-translate-x-0.5" />
            <span>Back to Reports</span>
          </Link>
          <div className="flex items-center gap-3">
            <div className="flex size-10 sm:size-11 items-center justify-center rounded-xl bg-primary/10 text-primary ring-1 ring-primary/20 shrink-0">
              <Clock className="size-5 sm:size-6" />
            </div>
            <div>
              <h1 className="text-2xl font-bold tracking-tight text-foreground sm:text-3xl">Stock Aging</h1>
              <p className="text-xs sm:text-sm text-muted-foreground mt-0.5">
                How long stock has sat since its last movement — track slow-moving inventory and dormant capital.
              </p>
            </div>
          </div>
        </div>
        <Button variant="outline" className="h-10 text-sm self-start sm:self-auto shadow-xs" onClick={() => refetch()} disabled={isFetching}>
          <RefreshCw className={`mr-2 size-4 ${isFetching ? "animate-spin" : ""}`} />
          Refresh
        </Button>
      </div>

      <div className="rounded-xl border border-border bg-card p-4 sm:p-5 shadow-xs flex flex-wrap items-end gap-4">
        <div className="grid gap-1.5 min-w-[180px]">
          <label className="text-xs font-medium text-muted-foreground uppercase tracking-wider">Idle at least</label>
          <select
            className="h-10 rounded-md border border-input bg-background px-3 text-sm focus:outline-hidden focus:ring-2 focus:ring-ring"
            value={minDays}
            onChange={(e) => {
              setMinDays(Number(e.target.value));
              setPage(0);
            }}
          >
            <option value={0}>Any age (All)</option>
            <option value={30}>30+ days</option>
            <option value={90}>90+ days</option>
            <option value={180}>180+ days</option>
            <option value={365}>1+ year</option>
          </select>
        </div>
        <WarehouseFilter
          value={warehouseId}
          onChange={(v) => {
            setWarehouseId(v);
            setPage(0);
          }}
        />
      </div>

      <div className="rounded-xl border border-border bg-card shadow-sm overflow-hidden">
        <div className="overflow-x-auto">
        <Table className="min-w-[850px] text-sm">
          <TableHeader>
            <TableRow className="bg-muted/50 hover:bg-muted/50 border-b border-border">
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Item</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Warehouse</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Unit</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 text-right">On Hand</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 text-right">Value</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Last Movement</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 text-right">Days Idle</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Bucket</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading ? (
              <TableSkeletonRows columns={8} />
            ) : isError ? (
              <TableErrorRow
                columns={8}
                title="Could not load the aging report"
                description="The stock aging report did not complete. Check your connection and try again."
                onRetry={refetch}
              />
            ) : rows.length === 0 ? (
              <TableRow>
                <TableCell colSpan={8} className="h-64 text-center">
                  <div className="flex flex-col items-center justify-center gap-2">
                    <div className="flex size-12 items-center justify-center rounded-full bg-muted">
                      <Clock className="size-6 text-muted-foreground" />
                    </div>
                    <p className="text-base font-semibold text-foreground">No stock to age</p>
                    <p className="max-w-sm text-sm text-muted-foreground">
                      No balance holds stock at this age. Stock appears once goods are received.
                    </p>
                  </div>
                </TableCell>
              </TableRow>
            ) : (
              rows.map((row) => (
                <TableRow
                  key={`${row.warehouseId}-${row.itemId}-${row.unitId}`}
                  className="transition-colors hover:bg-muted/50"
                >
                  <TableCell className="py-3.5 px-4 font-semibold text-foreground">
                    <div>{row.itemName}</div>
                    <span className="font-mono text-xs text-muted-foreground">
                      {row.sku}
                    </span>
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-sm text-muted-foreground">
                    {row.warehouseName}{" "}
                    <span className="text-xs">({row.warehouseCode})</span>
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-sm text-muted-foreground">{row.unitCode}</TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm font-semibold text-foreground">
                    {qty(row.onHand)}
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm text-muted-foreground">
                    {money(row.onHandValue)}
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-sm text-muted-foreground">
                    {row.lastMovementAt
                      ? new Date(row.lastMovementAt).toLocaleDateString()
                      : "—"}
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm font-semibold text-foreground">
                    {row.daysSinceMovement ?? "—"}
                  </TableCell>
                  <TableCell className="py-3.5 px-4">
                    <span
                      className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-semibold ${BUCKET_CLASS[row.ageBucket]}`}
                    >
                      {BUCKET_LABEL[row.ageBucket]}
                    </span>
                  </TableCell>
                </TableRow>
              ))
            )}
          </TableBody>
        </Table>
        </div>

        <div className="flex flex-col gap-3 border-t border-border bg-muted/20 px-4 py-3.5 text-sm sm:flex-row sm:items-center sm:justify-between">
          <div className="text-muted-foreground text-xs sm:text-sm">
            Showing <span className="font-medium text-foreground">{rows.length}</span> of{" "}
            <span className="font-medium text-foreground">{totalElements}</span> balances holding
            stock
          </div>
          <div className="flex items-center gap-1">
            <span className="mr-2 text-xs text-muted-foreground">
              Page {page + 1} of {totalPages || 1}
            </span>
            <Button
              variant="outline"
              size="icon"
              className="size-8"
              onClick={() => setPage((p) => Math.max(0, p - 1))}
              disabled={page === 0 || isLoading}
            >
              <ChevronLeft className="size-4" />
            </Button>
            <Button
              variant="outline"
              size="icon"
              className="size-8"
              onClick={() => setPage((p) => p + 1)}
              disabled={page >= totalPages - 1 || isLoading}
            >
              <ChevronRight className="size-4" />
            </Button>
          </div>
        </div>
      </div>
    </div>
  );
}
