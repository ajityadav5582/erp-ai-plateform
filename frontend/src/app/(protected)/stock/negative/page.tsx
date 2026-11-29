"use client";

import { useState } from "react";
import Link from "next/link";
import { TrendingDown, RefreshCw, ChevronLeft, ChevronRight, ArrowLeft } from "lucide-react";
import { useGetNegativeStockQuery } from "@/services/stock.service";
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

const qty = (n: number | null | undefined) => (n ?? 0).toLocaleString();

export default function NegativeStockPage() {
  const [page, setPage] = useState(0);
  const [pageSize] = useState(20);
  const [warehouseId, setWarehouseId] = useState<number | "">("");

  const { data, isLoading, isFetching, isError, refetch } = useGetNegativeStockQuery({
    page,
    size: pageSize,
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
            <div className="flex size-10 sm:size-11 items-center justify-center rounded-xl bg-destructive/10 text-destructive ring-1 ring-destructive/20 shrink-0">
              <TrendingDown className="size-5 sm:size-6" />
            </div>
            <div>
              <h1 className="text-2xl font-bold tracking-tight text-foreground sm:text-3xl">Negative Stock</h1>
              <p className="text-xs sm:text-sm text-muted-foreground mt-0.5">
                Balances that have gone below zero — an inventory integrity check for audit compliance.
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
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 text-right">Reserved</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 text-right">Available</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Assessment</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading ? (
              <TableSkeletonRows columns={7} />
            ) : isError ? (
              <TableErrorRow
                columns={7}
                title="Could not load the negative-stock check"
                description="The negative-stock report did not complete. Check your connection and try again."
                onRetry={refetch}
              />
            ) : rows.length === 0 ? (
              <TableRow>
                <TableCell colSpan={7} className="h-64 text-center">
                  <div className="flex flex-col items-center justify-center gap-2">
                    <div className="flex size-12 items-center justify-center rounded-full bg-emerald-100 text-emerald-600 dark:bg-emerald-950/60 dark:text-emerald-400">
                      <TrendingDown className="size-6" />
                    </div>
                    <p className="text-base font-semibold text-foreground">
                      No negative balances detected
                    </p>
                    <p className="max-w-md text-sm text-muted-foreground">
                      Every stock balance is at or above zero across all monitored warehouses. Goods are safely tracked.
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
                  <TableCell className="py-3.5 px-4 text-right text-sm font-semibold text-red-600">
                    {qty(row.onHand)}
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm text-muted-foreground">
                    {qty(row.reserved)}
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm text-muted-foreground">
                    {qty(row.available)}
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-sm">
                    {row.negativeStockAllowed ? (
                      <span className="inline-flex rounded-full bg-blue-100 px-2.5 py-0.5 text-xs font-medium text-blue-700 dark:bg-blue-950 dark:text-blue-400">
                        Backorder allowed
                      </span>
                    ) : (
                      <span className="inline-flex rounded-full bg-red-100 px-2.5 py-0.5 text-xs font-medium text-red-700 dark:bg-red-950 dark:text-red-400">
                        Discrepancy (Not allowed)
                      </span>
                    )}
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
            <span className="font-medium text-foreground">{totalElements}</span> negative balances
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
