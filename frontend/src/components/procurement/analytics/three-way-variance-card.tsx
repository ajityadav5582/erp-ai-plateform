"use client";

import * as React from "react";
import Link from "next/link";
import { ArrowRight, CheckCircle2, FileWarning, Lock } from "lucide-react";
import type { ThreeWayVarianceRow } from "@/services/procurement-analytics.service";
import { formatDate, formatMoney, formatQuantity } from "@/lib/procurement-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

interface ThreeWayVarianceCardProps {
  variances: ThreeWayVarianceRow[];
  authorized: boolean;
  isLoading: boolean;
}

export function ThreeWayVarianceCard({
  variances,
  authorized,
  isLoading,
}: ThreeWayVarianceCardProps) {
  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex items-center justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2 text-base font-semibold">
              <FileWarning className="size-4 text-amber-600 dark:text-amber-400" />
              <span>3-Way Match Variance Watch</span>
              {!isLoading && variances.length > 0 && (
                <span className="rounded-full bg-amber-500/15 px-2 py-0.5 text-xs font-semibold text-amber-700 dark:text-amber-300">
                  {variances.length}
                </span>
              )}
            </CardTitle>
            <CardDescription className="text-xs">
              Invoice lines whose billed unit price or quantity diverges from the PO / Goods Receipt.
            </CardDescription>
          </div>
          <Link
            href="/purchase-invoices"
            className="inline-flex shrink-0 items-center gap-1 text-xs font-medium text-primary hover:underline"
          >
            <span>Invoices</span>
            <ArrowRight className="size-3" />
          </Link>
        </div>
      </CardHeader>

      <CardContent className="p-0">
        {isLoading ? (
          <div className="space-y-3 p-4">
            <Skeleton className="h-12 w-full" />
            <Skeleton className="h-12 w-full" />
          </div>
        ) : !authorized ? (
          <div className="flex items-center justify-center gap-2 py-10 text-xs text-muted-foreground">
            <Lock className="size-4" />
            <span>Requires PO, GRN, and purchase invoice view permissions.</span>
          </div>
        ) : variances.length === 0 ? (
          <div className="flex flex-col items-center justify-center p-8 text-center text-muted-foreground">
            <CheckCircle2 className="size-9 text-emerald-500/60" />
            <p className="mt-2 text-xs font-medium text-foreground">
              Zero 3-way price or quantity variances detected in this window.
            </p>
          </div>
        ) : (
          <div className="divide-y divide-border/60">
            {variances.map((row, idx) => {
              const priceUp = row.priceVariancePerUnit > 0;
              return (
                <div
                  key={`${row.invoiceId}-${row.itemCode}-${idx}`}
                  className="flex flex-col justify-between gap-2 p-4 hover:bg-muted/30 sm:flex-row sm:items-center"
                >
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-xs font-semibold text-foreground">
                        {row.invoiceNumber}
                      </span>
                      <span className="text-xs font-medium text-foreground">
                        {row.itemName}
                      </span>
                      <span className="rounded bg-muted px-1.5 py-0.5 font-mono text-[10px] text-muted-foreground">
                        {row.itemCode}
                      </span>
                      {row.priceVariancePercent != null &&
                        Math.abs(row.priceVariancePerUnit) > 0.01 && (
                          <span
                            className={cn(
                              "rounded px-1.5 py-0.5 font-mono text-[10px] font-semibold",
                              priceUp
                                ? "bg-rose-500/15 text-rose-700 dark:text-rose-300"
                                : "bg-emerald-500/10 text-emerald-700 dark:text-emerald-400"
                            )}
                          >
                            {priceUp
                              ? `+${row.priceVariancePercent}%`
                              : `${row.priceVariancePercent}%`}
                          </span>
                        )}
                    </div>
                    <div className="flex flex-wrap gap-x-3 gap-y-0.5 text-[11px] text-muted-foreground">
                      <span>{row.supplierName}</span>
                      <span>· {formatDate(row.invoiceDate)}</span>
                      {row.poNumber && <span>· PO {row.poNumber}</span>}
                      {row.grnNumber && <span>· GRN {row.grnNumber}</span>}
                    </div>
                    <div className="flex flex-wrap gap-x-3 text-[11px] font-mono text-muted-foreground">
                      <span>
                        PO: {formatMoney(row.poUnitPrice, row.currency)} → Billed:{" "}
                        {formatMoney(row.billedUnitPrice, row.currency)}
                      </span>
                      {Math.abs(row.qtyVariance) > 0.0001 && (
                        <span>
                          · Qty GRN: {formatQuantity(row.receivedQuantity)} → Billed:{" "}
                          {formatQuantity(row.billedQuantity)} {row.uomCode}
                        </span>
                      )}
                    </div>
                  </div>

                  <div className="flex items-center justify-between gap-3 sm:justify-end">
                    <div className="text-left sm:text-right">
                      <div className="font-mono text-xs font-semibold text-foreground">
                        {formatMoney(row.monetaryImpact, row.currency)}
                      </div>
                      <span className="text-[10px] text-muted-foreground">
                        Total impact
                      </span>
                    </div>
                    <Button asChild size="sm" variant="outline" className="h-8 gap-1 text-xs">
                      <Link href="/purchase-invoices">
                        <span>Inspect</span>
                        <ArrowRight className="size-3" />
                      </Link>
                    </Button>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </CardContent>
    </Card>
  );
}
