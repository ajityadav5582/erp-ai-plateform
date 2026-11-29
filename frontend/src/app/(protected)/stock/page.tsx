"use client";

import { useState } from "react";
import Link from "next/link";
import { Package, RefreshCw, ChevronLeft, ChevronRight, ArrowLeft } from "lucide-react";
import { useGetStockOnHandQuery } from "@/services/stock.service";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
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

export default function StockPage() {
  const [page, setPage] = useState(0);
  const [pageSize] = useState(20);
  const [inStockOnly, setInStockOnly] = useState(false);
  const [warehouseId, setWarehouseId] = useState<number | "">("");

  const { data, isLoading, isFetching, isError, refetch } = useGetStockOnHandQuery({
    page,
    size: pageSize,
    sort: "itemName,asc",
    inStockOnly,
    warehouseId: warehouseId || undefined,
  });

  const rows = data?.content ?? [];
  const totalElements = data?.totalElements ?? 0;
  const totalPages = data?.totalPages ?? 0;
  const fmt = (n: number) => (n ?? 0).toLocaleString();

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
          <h1 className="text-2xl font-bold tracking-tight text-foreground sm:text-3xl">Stock on Hand</h1>
          <p className="text-xs sm:text-sm text-muted-foreground mt-0.5">
            Current physical and available stock quantities per warehouse, item and unit of measure.
          </p>
        </div>
        <Button variant="outline" size="sm" onClick={() => refetch()} disabled={isFetching} className="h-10 px-4 text-xs sm:text-sm shadow-xs self-start sm:self-auto">
          <RefreshCw className={`mr-2 size-4 ${isFetching ? "animate-spin" : ""}`} />
          Refresh
        </Button>
      </div>

      <div className="flex flex-wrap items-center gap-4 bg-card p-4 sm:p-5 rounded-xl border border-border shadow-xs">
        <label className="flex h-10 items-center gap-2 text-xs sm:text-sm font-medium text-foreground cursor-pointer">
          <input
            type="checkbox"
            checked={inStockOnly}
            onChange={(e) => {
              setInStockOnly(e.target.checked);
              setPage(0);
            }}
            className="size-4 rounded border-input"
          />
          In stock only
        </label>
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
        <Table className="min-w-[800px] text-sm">
          <TableHeader className="bg-muted/40">
            <TableRow className="h-11">
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4">Item</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4">SKU</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4">Warehouse</TableHead>
              <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4">Unit</TableHead>
              <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4">On Hand</TableHead>
              <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4">Reserved</TableHead>
              <TableHead className="text-right font-semibold text-primary text-xs uppercase tracking-wider px-4">Available</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading ? (
              <TableSkeletonRows columns={7} />
            ) : isError ? (
              <TableErrorRow
                columns={7}
                title="Could not load stock levels"
                description="The stock on-hand report did not complete. Check your connection and try again."
                onRetry={refetch}
              />
            ) : rows.length === 0 ? (
              <TableRow>
                <TableCell colSpan={7} className="h-64 text-center">
                  <div className="flex flex-col items-center justify-center gap-2">
                    <div className="flex size-12 items-center justify-center rounded-full bg-muted">
                      <Package className="size-6 text-muted-foreground" />
                    </div>
                    <p className="text-base font-semibold text-foreground">No stock records</p>
                    <p className="max-w-sm text-sm text-muted-foreground">
                      {inStockOnly
                        ? "No items currently have stock on hand."
                        : "No stock balances yet. Stock appears once goods are received."}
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
                  <TableCell className="font-semibold text-foreground py-3.5 px-4">{row.itemName}</TableCell>
                  <TableCell className="font-mono text-xs text-muted-foreground py-3.5 px-4">{row.sku}</TableCell>
                  <TableCell className="text-muted-foreground py-3.5 px-4">
                    <span className="font-medium text-foreground">{row.warehouseName}</span>{" "}
                    <span className="text-xs font-mono">({row.warehouseCode})</span>
                  </TableCell>
                  <TableCell className="text-muted-foreground py-3.5 px-4">
                    <Badge variant="outline" className="text-xs px-2 py-0.5">{row.unitCode}</Badge>
                  </TableCell>
                  <TableCell className="text-right font-semibold text-foreground py-3.5 px-4">
                    {fmt(row.onHand)}
                  </TableCell>
                  <TableCell className="text-right text-muted-foreground py-3.5 px-4">
                    {fmt(row.reserved)}
                  </TableCell>
                  <TableCell className="text-right font-bold text-primary py-3.5 px-4">
                    {fmt(row.available)}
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
            <span className="font-medium text-foreground">{totalElements}</span> total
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
