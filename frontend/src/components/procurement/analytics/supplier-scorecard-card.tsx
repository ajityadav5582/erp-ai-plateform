"use client";

import * as React from "react";
import Link from "next/link";
import { ArrowRight, Building2, Lock } from "lucide-react";
import type { SupplierScorecardRow } from "@/services/procurement-analytics.service";
import { formatMoney } from "@/lib/procurement-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

interface SupplierScorecardCardProps {
  suppliers: SupplierScorecardRow[];
  totalBilledSpend: number;
  currency: string;
  authorized: boolean;
  isLoading: boolean;
}

function VatBadge({ status }: { status: string }) {
  if (status === "VAT_REGISTERED") {
    return (
      <span className="rounded bg-emerald-500/10 px-1.5 py-0.5 text-[10px] font-semibold text-emerald-700 dark:text-emerald-400">
        VAT
      </span>
    );
  }
  if (status === "PAN_ONLY") {
    return (
      <span className="rounded bg-amber-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-amber-800 dark:text-amber-300">
        PAN Only
      </span>
    );
  }
  return (
    <span className="rounded bg-muted px-1.5 py-0.5 text-[10px] font-medium text-muted-foreground">
      Tax Unverified
    </span>
  );
}

export function SupplierScorecardCard({
  suppliers,
  totalBilledSpend,
  currency,
  authorized,
  isLoading,
}: SupplierScorecardCardProps) {
  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="flex flex-row items-start justify-between gap-2 border-b border-border/60 pb-3">
        <div>
          <CardTitle className="flex items-center gap-2 text-base font-semibold">
            <Building2 className="size-4 text-primary" />
            <span>Supplier Spend & Performance Scorecard ({currency})</span>
          </CardTitle>
          <CardDescription className="text-xs">
            Vendor concentration ({formatMoney(totalBilledSpend, currency)} total), OTD%, return rate, and open AP.
          </CardDescription>
        </div>
        <Link
          href="/suppliers"
          className="inline-flex shrink-0 items-center gap-1 text-xs font-medium text-primary hover:underline"
        >
          <span>Directory</span>
          <ArrowRight className="size-3" />
        </Link>
      </CardHeader>

      <CardContent className="pt-4">
        {isLoading ? (
          <div className="space-y-3">
            {Array.from({ length: 4 }).map((_, i) => (
              <Skeleton key={i} className="h-14 w-full rounded-lg" />
            ))}
          </div>
        ) : !authorized ? (
          <div className="flex items-center justify-center gap-2 py-10 text-xs text-muted-foreground">
            <Lock className="size-4" />
            <span>Requires invoice or purchase order view permission.</span>
          </div>
        ) : suppliers.length === 0 ? (
          <div className="py-10 text-center text-xs text-muted-foreground">
            No supplier spend activity in {currency} for this window.
          </div>
        ) : (
          <div className="space-y-3.5">
            {suppliers.map((sup) => (
              <div
                key={sup.supplierId}
                className="space-y-2 rounded-lg border border-border/60 bg-muted/20 p-3"
              >
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <span className="truncate text-sm font-semibold text-foreground">
                        {sup.supplierName}
                      </span>
                      <span className="font-mono text-[10px] text-muted-foreground">
                        {sup.supplierCode}
                      </span>
                      <VatBadge status={sup.vatStatus} />
                    </div>
                    <div className="mt-0.5 flex flex-wrap items-center gap-x-3 gap-y-0.5 text-[11px] text-muted-foreground">
                      <span>{sup.orderCount} POs</span>
                      <span>· {sup.invoiceCount} Bills</span>
                      {sup.onTimeDeliveryPercent != null && (
                        <span
                          className={cn(
                            sup.onTimeDeliveryPercent >= 85
                              ? "text-emerald-700 dark:text-emerald-400"
                              : sup.onTimeDeliveryPercent >= 60
                                ? "text-amber-700 dark:text-amber-400"
                                : "text-destructive"
                          )}
                        >
                          · OTD {sup.onTimeDeliveryPercent}%
                        </span>
                      )}
                      {sup.returnRatePercent != null && sup.returnRatePercent > 0 && (
                        <span className="text-rose-700 dark:text-rose-400">
                          · Return {sup.returnRatePercent}%
                        </span>
                      )}
                    </div>
                  </div>

                  <div className="text-right font-mono">
                    <div className="text-xs font-semibold text-foreground sm:text-sm">
                      {formatMoney(sup.billedSpend, currency)}
                    </div>
                    <div className="text-[11px] text-muted-foreground">
                      {sup.spendSharePercent}% share
                      {sup.openPayable > 0 && (
                        <span className="text-destructive">
                          {" "}· Due {formatMoney(sup.openPayable, currency)}
                        </span>
                      )}
                    </div>
                  </div>
                </div>

                {/* Spend concentration bar */}
                <div className="h-1.5 w-full overflow-hidden rounded-full bg-muted">
                  <div
                    className="h-full rounded-full bg-primary transition-all duration-300"
                    style={{
                      width: `${Math.min(100, Math.max(sup.spendSharePercent > 0 ? 4 : 0, sup.spendSharePercent))}%`,
                    }}
                  />
                </div>
              </div>
            ))}
          </div>
        )}
      </CardContent>
    </Card>
  );
}
