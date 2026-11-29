"use client";

import { useState } from "react";
import Link from "next/link";
import { Coins, RefreshCw, ChevronLeft, ChevronRight, AlertCircle, ArrowLeft } from "lucide-react";
import { useGetStockValuationQuery } from "@/services/stock.service";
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

const money = (n: number | null | undefined) =>
  (n ?? 0).toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 });

const qty = (n: number | null | undefined) => (n ?? 0).toLocaleString();

export default function StockValuationPage() {
  const [page, setPage] = useState(0);
  const [pageSize] = useState(20);
  const [warehouseId, setWarehouseId] = useState<number | "">("");

  const { data, isLoading, isFetching, isError, refetch } = useGetStockValuationQuery({
    page,
    size: pageSize,
    warehouseId: warehouseId || undefined,
  });

  const rows = data?.rows.content ?? [];
  const totalElements = data?.rows.totalElements ?? 0;
  const totalPages = data?.rows.totalPages ?? 0;

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 border-b border-border/80 pb-5 sm:pb-6">
        <div>
          <Link
            href="/reports"
            className="inline-flex items-center gap-1.5 text-xs sm:text-sm font-medium text-muted-foreground hover:text-foreground transition-colors group mb-1.5"
          >
            <ArrowLeft className="size-4 transition-transform group-hover:-translate-x-0.5" />
            <span>Back to Reports</span>
          </Link>
          <h1 className="text-2xl font-bold tracking-tight text-foreground sm:text-3xl">Stock Valuation</h1>
          <p className="text-xs sm:text-sm text-muted-foreground mt-0.5">
            Physical stock on hand valued against item purchase cost basis, most valuable first.
          </p>
        </div>
        <Button variant="outline" size="sm" onClick={() => refetch()} disabled={isFetching} className="h-10 px-4 text-xs sm:text-sm shadow-xs self-start sm:self-auto">
          <RefreshCw className={`mr-2 size-4 ${isFetching ? "animate-spin" : ""}`} />
          Refresh
        </Button>
      </div>

      <div className="flex flex-wrap items-center gap-4 bg-card p-4 sm:p-5 rounded-xl border border-border shadow-xs">
        <WarehouseFilter
          value={warehouseId}
          onChange={(v) => {
            setWarehouseId(v);
            setPage(0);
          }}
        />
      </div>

      {data && (
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
          <div className="rounded-xl border border-border bg-card p-4 sm:p-5 shadow-xs">
            <span className="text-xs sm:text-sm font-medium text-muted-foreground">On-hand Valuation</span>
            <div className="text-2xl sm:text-3xl font-bold tracking-tight text-foreground mt-1">{money(data.totalOnHandValue)}</div>
            <p className="text-xs text-muted-foreground mt-1">Total inventory capital</p>
          </div>
          <div className="rounded-xl border border-border bg-card p-4 sm:p-5 shadow-xs">
            <span className="text-xs sm:text-sm font-medium text-muted-foreground">Reserved Value</span>
            <div className="text-2xl sm:text-3xl font-bold tracking-tight text-amber-600 dark:text-amber-400 mt-1">{money(data.totalReservedValue)}</div>
            <p className="text-xs text-muted-foreground mt-1">Committed to active orders</p>
          </div>
          <div className="rounded-xl border border-border bg-card p-4 sm:p-5 shadow-xs">
            <span className="text-xs sm:text-sm font-medium text-muted-foreground">Available Value</span>
            <div className="text-2xl sm:text-3xl font-bold tracking-tight text-emerald-600 dark:text-emerald-400 mt-1">{money(data.totalAvailableValue)}</div>
            <p className="text-xs text-muted-foreground mt-1">Free to sell or issue</p>
          </div>
          <div className="rounded-xl border border-border bg-card p-4 sm:p-5 shadow-xs">
            <span className="text-xs sm:text-sm font-medium text-muted-foreground">Valued SKU Count</span>
            <div className="text-2xl sm:text-3xl font-bold tracking-tight text-primary mt-1">{data.itemsValued}</div>
            <p className="text-xs text-muted-foreground mt-1">SKUs with positive balance</p>
          </div>
        </div>
      )}

      {data && data.itemsMissingCost > 0 && (
        <div className="flex items-start gap-2.5 rounded-xl border border-amber-300 bg-amber-50 p-4 text-xs sm:text-sm text-amber-800 dark:border-amber-800 dark:bg-amber-950 dark:text-amber-300 shadow-2xs">
          <AlertCircle className="mt-0.5 size-4.5 shrink-0" />
          <span>
            {data.itemsMissingCost} item{data.itemsMissingCost === 1 ? "" : "s"} hold stock but
            have no purchase price on file, so they are valued at zero. Set a purchase price on
            those items for the total to be complete.
          </span>
        </div>
      )}

      <p className="text-xs text-muted-foreground">
        Indicative valuation: the unit cost is the item master&apos;s purchase price, not the cost
        actually paid on the movement that brought the stock in.
      </p>

      <div className="rounded-xl border border-border bg-card shadow-sm overflow-hidden">
        <div className="overflow-x-auto">
        <Table className="min-w-[850px] text-sm">
          <TableHeader className="bg-muted/40">
            <TableRow className="h-11">
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4">Item</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4">Warehouse</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4">Unit</TableHead>
              <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4">On Hand</TableHead>
              <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4">Reserved</TableHead>
              <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4">Unit Cost</TableHead>
              <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4">On-hand Value</TableHead>
              <TableHead className="text-right font-semibold text-primary text-xs uppercase tracking-wider px-4">Available Value</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading ? (
              <TableSkeletonRows columns={8} />
            ) : isError ? (
              <TableErrorRow
                columns={8}
                title="Could not load the valuation"
                description="The stock valuation report did not complete. Check your connection and try again."
                onRetry={refetch}
              />
            ) : rows.length === 0 ? (
              <TableRow>
                <TableCell colSpan={8} className="h-64 text-center">
                  <div className="flex flex-col items-center justify-center gap-2">
                    <div className="flex size-12 items-center justify-center rounded-full bg-muted">
                      <Coins className="size-6 text-muted-foreground" />
                    </div>
                    <p className="text-base font-semibold text-foreground">Nothing to value</p>
                    <p className="max-w-sm text-sm text-muted-foreground">
                      No stock balances carry a quantity. Stock appears once goods are received.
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
                  <TableCell className="font-semibold text-foreground py-3.5 px-4 text-sm">
                    {row.itemName}
                    <span className="ml-2 font-mono text-xs text-muted-foreground">
                      {row.sku}
                    </span>
                  </TableCell>
                  <TableCell className="text-muted-foreground py-3.5 px-4 text-sm">
                    <span className="font-medium text-foreground">{row.warehouseName}</span>{" "}
                    <span className="text-xs font-mono">({row.warehouseCode})</span>
                  </TableCell>
                  <TableCell className="text-muted-foreground py-3.5 px-4 text-sm">{row.unitCode}</TableCell>
                  <TableCell className="text-right text-muted-foreground font-semibold py-3.5 px-4 text-sm font-mono">
                    {qty(row.onHand)}
                  </TableCell>
                  <TableCell className="text-right text-muted-foreground py-3.5 px-4 text-sm font-mono">
                    {qty(row.reserved)}
                  </TableCell>
                  <TableCell className="text-right text-muted-foreground py-3.5 px-4 text-sm font-mono">
                    {row.costBasisMissing ? (
                      <span className="italic text-amber-600 font-normal">not set</span>
                    ) : (
                      money(row.unitCost)
                    )}
                  </TableCell>
                  <TableCell className="text-right font-bold text-foreground py-3.5 px-4 text-sm font-mono">
                    {money(row.onHandValue)}
                  </TableCell>
                  <TableCell className="text-right font-bold text-primary py-3.5 px-4 text-sm font-mono">
                    {money(row.availableValue)}
                  </TableCell>
                </TableRow>
              ))
            )}
          </TableBody>
        </Table>
        </div>

        <div className="flex flex-col gap-3 border-t border-border bg-muted/20 px-4 py-3 text-sm sm:flex-row sm:items-center sm:justify-between">
          <div className="text-muted-foreground">
            Showing <span className="font-medium text-foreground">{rows.length}</span> of{" "}
            <span className="font-medium text-foreground">{totalElements}</span> valued rows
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
