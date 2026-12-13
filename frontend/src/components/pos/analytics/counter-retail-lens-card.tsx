"use client";

import * as React from "react";
import {
  Barcode,
  LayoutGrid,
  ParkingMeter,
  RotateCcw,
  ShoppingBasket,
} from "lucide-react";
import type { CounterRetailBreakdown } from "@/services/pos-analytics.service";
import { formatPosMoney, formatPosPercent } from "@/lib/pos-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";

interface CounterRetailLensCardProps {
  counterRetail: CounterRetailBreakdown | null | undefined;
  businessType: string | null | undefined;
  currency: string;
  isLoading: boolean;
}

export function CounterRetailLensCard({
  counterRetail,
  businessType,
  currency,
  isLoading,
}: CounterRetailLensCardProps) {
  const basket = counterRetail?.basketMetrics;

  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2 text-base font-semibold">
              <ShoppingBasket className="size-4 text-primary" />
              <span>Counter Velocity, Scan Rate &amp; Return Watch</span>
            </CardTitle>
            <CardDescription className="text-xs">
              Basket depth, barcode vs. manual/quick-grid speed, parked carts, and returned SKUs ({businessType || "Retail"}).
            </CardDescription>
          </div>
          {basket && (
            <span className="inline-flex items-center gap-1.5 rounded-md bg-muted px-2.5 py-1 text-[11px] font-medium text-foreground tabular-nums">
              <LayoutGrid className="size-3 text-primary" />
              {basket.activeQuickItemTilesCount} active quick tiles
            </span>
          )}
        </div>
      </CardHeader>

      <CardContent className="p-4">
        {isLoading ? (
          <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
            <Skeleton className="h-36 w-full rounded-lg" />
            <Skeleton className="h-36 w-full rounded-lg" />
          </div>
        ) : !counterRetail || !basket ? (
          <p className="py-6 text-center text-xs text-muted-foreground">
            Counter retail telemetry unavailable.
          </p>
        ) : (
          <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
            {/* Basket & Scan Adoption */}
            <div className="space-y-3 rounded-lg border border-border/60 bg-muted/15 p-3.5">
              <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-4">
                <div className="rounded-md border border-border/60 bg-background p-2.5">
                  <span className="text-[10px] text-muted-foreground">Avg Lines / Bill</span>
                  <p className="mt-0.5 text-sm font-bold tabular-nums">
                    {basket.avgLinesPerBill}
                  </p>
                </div>
                <div className="rounded-md border border-border/60 bg-background p-2.5">
                  <span className="text-[10px] text-muted-foreground">Avg Units / Bill</span>
                  <p className="mt-0.5 text-sm font-bold tabular-nums">
                    {basket.avgUnitsPerBill}
                  </p>
                </div>
                <div className="rounded-md border border-border/60 bg-background p-2.5">
                  <span className="text-[10px] text-muted-foreground">Multi-Item Bills</span>
                  <p className="mt-0.5 text-sm font-bold tabular-nums">
                    {basket.multiItemBillCount}
                    <span className="ml-1 text-[10px] font-normal text-muted-foreground">
                      / {basket.totalCompletedBills}
                    </span>
                  </p>
                </div>
                <div className="rounded-md border border-amber-500/30 bg-amber-500/5 p-2.5">
                  <span className="flex items-center gap-1 text-[10px] text-amber-700 dark:text-amber-300">
                    <ParkingMeter className="size-3" /> Open Parked
                  </span>
                  <p className="mt-0.5 text-sm font-bold tabular-nums">
                    {basket.abandonedParkedCount}
                  </p>
                </div>
              </div>

              <div className="space-y-1.5 rounded-md border border-border/60 bg-background p-3">
                <div className="flex items-center justify-between text-xs">
                  <span className="inline-flex items-center gap-1.5 font-medium text-foreground">
                    <Barcode className="size-3.5 text-primary" /> Barcode Scan Adoption
                  </span>
                  <span className="font-bold tabular-nums text-foreground">
                    {formatPosPercent(basket.barcodeScanAdoptionPercent)}
                  </span>
                </div>
                <div className="h-2 w-full overflow-hidden rounded-full bg-muted">
                  <div
                    className="h-full rounded-full bg-emerald-500 transition-all"
                    style={{
                      width: `${Math.min(100, Math.max(0, basket.barcodeScanAdoptionPercent))}%`,
                    }}
                  />
                </div>
                <p className="text-[10px] text-muted-foreground tabular-nums">
                  {basket.scannedLineCount} barcode-scanned lines vs.{" "}
                  {basket.manualOrGridLineCount} quick-grid / manual SKU lines.
                </p>
              </div>
            </div>

            {/* High Return / Voided SKU Watch */}
            <div className="space-y-2.5 rounded-lg border border-border/60 bg-muted/15 p-3.5">
              <p className="flex items-center gap-1.5 text-xs font-semibold text-foreground">
                <RotateCcw className="size-3.5 text-orange-600 dark:text-orange-400" />
                <span>Returned &amp; Voided SKU Watch</span>
              </p>

              {counterRetail.highReturnItems.length === 0 ? (
                <div className="flex h-28 items-center justify-center rounded-md border border-dashed border-border/70 text-xs text-muted-foreground">
                  Zero returned or voided SKUs recorded in this window.
                </div>
              ) : (
                <div className="divide-y divide-border/50 rounded-md border border-border/60 bg-background">
                  {counterRetail.highReturnItems.map((item, idx) => (
                    <div
                      key={item.itemId ?? `${item.itemCode}-${idx}`}
                      className="flex items-center justify-between gap-2 px-3 py-2 text-xs"
                    >
                      <div className="min-w-0">
                        <p className="truncate font-medium text-foreground">
                          {item.itemName || item.itemCode}
                        </p>
                        <p className="text-[10px] text-muted-foreground tabular-nums">
                          {item.returnedQuantity} units · {item.eventCount} return/void bills
                        </p>
                      </div>
                      <span className="shrink-0 font-bold tabular-nums text-rose-600 dark:text-rose-400">
                        {formatPosMoney(item.returnedAmount, currency)}
                      </span>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}
      </CardContent>
    </Card>
  );
}
